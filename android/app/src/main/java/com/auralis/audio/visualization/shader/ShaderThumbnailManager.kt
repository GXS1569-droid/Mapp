package com.auralis.audio.visualization.shader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.util.Log
import android.util.LruCache
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfInputType
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.ShaderBufferFormat
import com.auralis.audio.domain.model.ShaderChannelBinding
import com.auralis.audio.domain.model.ShaderChannelInputKind
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderLibraryEntry
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import com.auralis.audio.domain.model.ShaderThumbnailStatus
import com.auralis.audio.domain.model.ShaderUniformLocations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lazy, memory-bounded, disk-cached shader thumbnail generator & cache.
 *
 * Uses a single shared offscreen EGL14 Pbuffer GLES 3.0 context on a dedicated single-thread
 * dispatcher, reusing [ShaderProgramManager], [ShaderPassFramebufferPool], [AudioTextureBridge],
 * and [UserImageTextureLoader]. Never renders on the main UI thread and never spawns per-item
 * EGL contexts.
 */
class ShaderThumbnailManager(
    context: Context,
    private val onThumbnailUpdated: suspend (shaderId: String, path: String?, status: ShaderThumbnailStatus) -> Unit = { _, _, _ -> }
) {
    private val appContext = context.applicationContext
    private val diskCacheDir = File(appContext.cacheDir, "shader_thumbnails").apply { mkdirs() }

    private val glExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "AuralisShaderThumbGL").apply { isDaemon = true }
    }
    private val glDispatcher: CoroutineDispatcher = glExecutor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + glDispatcher)

    private val _thumbnailRevision = MutableStateFlow(0L)
    val thumbnailRevision: StateFlow<Long> = _thumbnailRevision.asStateFlow()

    // Bounded 8 MiB bitmap LRU cache (~55 thumbnails at 256x144 ARGB_8888)
    private val memoryCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val failedKeys = ConcurrentHashMap.newKeySet<String>()

    // Single shared offscreen EGL + GL resources (accessed strictly on glDispatcher thread)
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var programManager: ShaderProgramManager? = null
    private var fboPool: ShaderPassFramebufferPool? = null
    private var audioTextureBridge: AudioTextureBridge? = null
    private var userImageLoader: UserImageTextureLoader? = null
    private var quadVbo: Int = 0
    private var quadVerticesBuffer: FloatBuffer? = null
    private var readPixelsBuffer: ByteBuffer? = null

    fun getMemoryCachedBitmap(entry: ShaderLibraryEntry): Bitmap? {
        val key = cacheKeyFor(entry)
        return memoryCache.get(key)?.takeIf { !it.isRecycled }
    }

    fun isGenerationFailed(entry: ShaderLibraryEntry): Boolean {
        return cacheKeyFor(entry) in failedKeys
    }

    fun requestThumbnail(
        entry: ShaderLibraryEntry,
        forceRegenerate: Boolean = false
    ) {
        val key = cacheKeyFor(entry)
        if (!forceRegenerate) {
            val cached = memoryCache.get(key)
            if (cached != null && !cached.isRecycled) return
            if (key in failedKeys) return
        } else {
            failedKeys.remove(key)
            memoryCache.remove(key)
        }

        if (!inFlightKeys.add(key)) return

        scope.launch {
            try {
                if (!entry.canActivateInVisualizer ||
                    entry.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED
                ) {
                    failedKeys.add(key)
                    onThumbnailUpdated(entry.id, null, ShaderThumbnailStatus.UNAVAILABLE)
                    _thumbnailRevision.value = _thumbnailRevision.value + 1L
                    return@launch
                }

                val targetFile = diskFileForKey(key)
                if (!forceRegenerate && targetFile.exists() && targetFile.length() > 0L) {
                    val decoded = withContext(Dispatchers.IO) {
                        runCatching { BitmapFactory.decodeFile(targetFile.absolutePath) }.getOrNull()
                    }
                    if (decoded != null) {
                        memoryCache.put(key, decoded)
                        onThumbnailUpdated(entry.id, targetFile.absolutePath, ShaderThumbnailStatus.READY)
                        _thumbnailRevision.value = _thumbnailRevision.value + 1L
                        return@launch
                    }
                }

                val rendered = renderOffscreenThumbnail(entry.definition)
                if (rendered != null) {
                    val savedPath = withContext(Dispatchers.IO) {
                        saveBitmapAtomically(targetFile, rendered)
                    }
                    memoryCache.put(key, rendered)
                    failedKeys.remove(key)
                    onThumbnailUpdated(entry.id, savedPath, ShaderThumbnailStatus.READY)
                } else {
                    failedKeys.add(key)
                    onThumbnailUpdated(entry.id, null, ShaderThumbnailStatus.FAILED)
                }
                _thumbnailRevision.value = _thumbnailRevision.value + 1L
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "Thumbnail generation failed for ${entry.id}", t)
                failedKeys.add(key)
                runCatching {
                    onThumbnailUpdated(entry.id, null, ShaderThumbnailStatus.FAILED)
                }
                _thumbnailRevision.value = _thumbnailRevision.value + 1L
            } finally {
                inFlightKeys.remove(key)
            }
        }
    }

    fun invalidateThumbnail(shaderId: String) {
        val prefix = sanitizeKey(shaderId) + "_"
        memoryCache.snapshot().keys.filter { it.startsWith(prefix) || it == sanitizeKey(shaderId) }
            .forEach { memoryCache.remove(it) }
        failedKeys.removeIf { it.startsWith(prefix) || it == sanitizeKey(shaderId) }
        diskCacheDir.listFiles()?.forEach { file ->
            if (file.name.startsWith(prefix)) {
                file.delete()
            }
        }
        _thumbnailRevision.value = _thumbnailRevision.value + 1L
    }

    fun release() {
        scope.launch {
            releaseGlResourcesInternal()
        }
    }

    private fun cacheKeyFor(entry: ShaderLibraryEntry): String {
        return "${sanitizeKey(entry.id)}_${sanitizeKey(entry.definition.programCacheKey())}"
    }

    private fun diskFileForKey(key: String): File =
        File(diskCacheDir, "${sanitizeKey(key)}.jpg")

    private fun sanitizeKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(120)

    private fun ensureOffscreenEglContext(): Boolean {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY &&
            eglContext != EGL14.EGL_NO_CONTEXT &&
            eglSurface != EGL14.EGL_NO_SURFACE
        ) {
            return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        }

        releaseGlResourcesInternal()

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] <= 0 || configs[0] == null
        ) {
            EGL14.eglTerminate(display)
            return false
        }
        val config = configs[0]!!

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL14.EGL_NONE
        )
        val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (context == EGL14.EGL_NO_CONTEXT) {
            EGL14.eglTerminate(display)
            return false
        }

        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, THUMB_WIDTH,
            EGL14.EGL_HEIGHT, THUMB_HEIGHT,
            EGL14.EGL_NONE
        )
        val surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
        if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, context)) {
            EGL14.eglDestroyContext(display, context)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            EGL14.eglTerminate(display)
            return false
        }

        eglDisplay = display
        eglContext = context
        eglSurface = surface

        val pm = ShaderProgramManager(maxCachedPrograms = 12)
        val pool = ShaderPassFramebufferPool()
        val bridge = AudioTextureBridge().apply { ensureInitialized() }
        val imgLoader = UserImageTextureLoader(appContext, maxDimensionPx = 256)

        val quadBuf = ByteBuffer.allocateDirect(4 * 4 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(
                    floatArrayOf(
                        -1f, -1f, 0f, 0f,
                        1f, -1f, 1f, 0f,
                        -1f, 1f, 0f, 1f,
                        1f, 1f, 1f, 1f
                    )
                )
                position(0)
            }
        val vboArr = IntArray(1)
        GLES30.glGenBuffers(1, vboArr, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboArr[0])
        quadBuf.position(0)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 4 * 4 * 4, quadBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        programManager = pm
        fboPool = pool
        audioTextureBridge = bridge
        userImageLoader = imgLoader
        quadVbo = vboArr[0]
        quadVerticesBuffer = quadBuf
        readPixelsBuffer = ByteBuffer.allocateDirect(THUMB_WIDTH * THUMB_HEIGHT * 4)
            .order(ByteOrder.nativeOrder())

        return true
    }

    private fun renderOffscreenThumbnail(definition: ShaderDefinition): Bitmap? {
        if (!ensureOffscreenEglContext()) return null
        val pm = programManager ?: return null
        val pool = fboPool ?: return null
        val bridge = audioTextureBridge ?: return null
        val imgLoader = userImageLoader ?: return null
        val readBuf = readPixelsBuffer ?: return null
        if (quadVbo == 0) return null

        val compileResult = pm.getOrCompileMultipass(definition)
        val compiled = compileResult.compiledPlan ?: return null

        val fboReady = pool.ensureConfigured(
            plan = compiled.plan,
            surfaceWidth = THUMB_WIDTH,
            surfaceHeight = THUMB_HEIGHT,
            qualityScale = 1.0f,
            preferredFormat = ShaderBufferFormat.RGBA8
        )
        if (!fboReady) return null
        pool.clearAllBuffers()

        val syntheticAudio = createSyntheticPreviewAudioSnapshot()
        bridge.upload(syntheticAudio)

        val isfDefaults = definition.resolvedIsfDocument()?.metadata?.defaultInputValues().orEmpty()
        val passTargetSize = IntArray(2)
        val imgSizeScratch = FloatArray(2)
        val channelBindings = arrayOfNulls<ShaderChannelBinding>(4)

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        // Render 2 warm-up frames so ping-pong/persistent buffers populate visibly
        val frameTimes = floatArrayOf(1.25f, 1.85f)
        for (frameIdx in frameTimes.indices) {
            val timeSec = frameTimes[frameIdx]
            val executionOrder = compiled.plan.executionOrder
            for (passIdx in executionOrder.indices) {
                val pass = executionOrder[passIdx]
                val program = compiled.orderedPassPrograms.getOrNull(passIdx)
                    ?: compiled.passPrograms[pass.kind]
                    ?: continue
                val u = program.uniforms

                pool.beginPassTarget(
                    pass = pass,
                    surfaceWidth = THUMB_WIDTH,
                    surfaceHeight = THUMB_HEIGHT,
                    outSize = passTargetSize
                )
                val passW = passTargetSize[0].toFloat()
                val passH = passTargetSize[1].toFloat()

                GLES30.glUseProgram(program.programId)
                val boundUnits = if (pass.kind == ShaderPassKind.ISF_PASS) {
                    bindPreviewIsfUniforms(
                        u = u,
                        passIndex = pass.passIndex,
                        passWidth = passW,
                        passHeight = passH,
                        timeSec = timeSec,
                        frameCount = frameIdx,
                        isfDefaults = isfDefaults,
                        pool = pool,
                        bridge = bridge,
                        imgLoader = imgLoader,
                        imgSizeScratch = imgSizeScratch,
                        audioSnapshot = syntheticAudio
                    )
                } else {
                    channelBindings.fill(null)
                    for (b in pass.channels) {
                        if (b.index in 0..3) channelBindings[b.index] = b
                    }
                    for (unit in 0 until 4) {
                        val b = channelBindings[unit]
                        val filter = b?.filter ?: ShaderTextureFilter.LINEAR
                        val wrap = b?.wrap ?: ShaderTextureWrap.CLAMP
                        when (b?.kind) {
                            ShaderChannelInputKind.AUDIO_FFT_WAVE -> bridge.bindAudioTexture(unit, filter, wrap)
                            ShaderChannelInputKind.TEXTURE_2D -> bridge.bindProceduralTexture(unit, filter, wrap)
                            ShaderChannelInputKind.BUFFER_A,
                            ShaderChannelInputKind.BUFFER_B,
                            ShaderChannelInputKind.BUFFER_C,
                            ShaderChannelInputKind.BUFFER_D -> {
                                val bufKind = b.kind.targetBufferKind()
                                val texId = if (bufKind != null) pool.readTextureId(bufKind) else 0
                                bridge.bindExternalTexture(unit, texId, filter, wrap)
                            }
                            ShaderChannelInputKind.USER_IMAGE ->
                                imgLoader.bindImageTexture(b.assetOrUri, unit, filter, wrap, bridge, imgSizeScratch)
                            else -> bridge.bindFallbackTexture(unit)
                        }
                        if (u.iChannels[unit] >= 0) GLES30.glUniform1i(u.iChannels[unit], unit)
                    }
                    bindPreviewShadertoyUniforms(u, passW, passH, timeSec, frameIdx, syntheticAudio)
                    4
                }

                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
                GLES30.glEnableVertexAttribArray(u.posAttrLoc)
                GLES30.glVertexAttribPointer(u.posAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
                if (u.uvAttrLoc >= 0) {
                    GLES30.glEnableVertexAttribArray(u.uvAttrLoc)
                    GLES30.glVertexAttribPointer(u.uvAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 8)
                }
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
                GLES30.glDisableVertexAttribArray(u.posAttrLoc)
                if (u.uvAttrLoc >= 0) GLES30.glDisableVertexAttribArray(u.uvAttrLoc)
                bridge.unbindAll(boundUnits)

                if (pass.isOffscreenSlot) {
                    pool.commitPassWrite(pass.targetSlotKey())
                }
            }
        }

        val finalSlot = compiled.plan.finalTargetSlotKey
        if (finalSlot != null) {
            val blit = pm.getOrCreateBlitProgram() ?: return null
            val texId = pool.readTextureId(finalSlot)
            if (texId == 0) return null
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, THUMB_WIDTH, THUMB_HEIGHT)
            GLES30.glUseProgram(blit.programId)
            bridge.bindExternalTexture(0, texId, ShaderTextureFilter.LINEAR, ShaderTextureWrap.CLAMP)
            if (blit.texLoc >= 0) GLES30.glUniform1i(blit.texLoc, 0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
            GLES30.glEnableVertexAttribArray(blit.posAttrLoc)
            GLES30.glVertexAttribPointer(blit.posAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 0)
            if (blit.uvAttrLoc >= 0) {
                GLES30.glEnableVertexAttribArray(blit.uvAttrLoc)
                GLES30.glVertexAttribPointer(blit.uvAttrLoc, 2, GLES30.GL_FLOAT, false, 16, 8)
            }
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glDisableVertexAttribArray(blit.posAttrLoc)
            if (blit.uvAttrLoc >= 0) GLES30.glDisableVertexAttribArray(blit.uvAttrLoc)
            bridge.unbindAll(1)
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        }

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glUseProgram(0)
        GLES30.glFinish()

        readBuf.clear()
        GLES30.glReadPixels(
            0, 0, THUMB_WIDTH, THUMB_HEIGHT,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, readBuf
        )
        readBuf.rewind()

        val rgba = ByteArray(THUMB_WIDTH * THUMB_HEIGHT * 4)
        readBuf.get(rgba)

        // Flip GL bottom-up buffer to Android top-down ARGB_8888 Bitmap
        val pixels = IntArray(THUMB_WIDTH * THUMB_HEIGHT)
        for (y in 0 until THUMB_HEIGHT) {
            val srcRow = (THUMB_HEIGHT - 1 - y) * THUMB_WIDTH * 4
            val dstRow = y * THUMB_WIDTH
            for (x in 0 until THUMB_WIDTH) {
                val i = srcRow + x * 4
                val r = rgba[i].toInt() and 0xFF
                val g = rgba[i + 1].toInt() and 0xFF
                val b = rgba[i + 2].toInt() and 0xFF
                val a = rgba[i + 3].toInt() and 0xFF
                pixels[dstRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(pixels, THUMB_WIDTH, THUMB_HEIGHT, Bitmap.Config.ARGB_8888)
    }

    private fun bindPreviewShadertoyUniforms(
        u: ShaderUniformLocations,
        w: Float,
        h: Float,
        timeSec: Float,
        frameCount: Int,
        audio: AudioAnalysisSnapshot
    ) {
        if (u.iResolution >= 0) GLES30.glUniform3f(u.iResolution, w, h, 1f)
        if (u.iTime >= 0) GLES30.glUniform1f(u.iTime, timeSec)
        if (u.iTimeDelta >= 0) GLES30.glUniform1f(u.iTimeDelta, 1f / 60f)
        if (u.iFrameRate >= 0) GLES30.glUniform1f(u.iFrameRate, 60f)
        if (u.iFrame >= 0) GLES30.glUniform1i(u.iFrame, frameCount)
        if (u.iMouse >= 0) GLES30.glUniform4f(u.iMouse, 0f, 0f, 0f, 0f)
        if (u.iDate >= 0) GLES30.glUniform4f(u.iDate, 2026f, 0f, 1f, 43200f)
        if (u.iSampleRate >= 0) GLES30.glUniform1f(u.iSampleRate, 48000f)
        if (u.uBass >= 0) GLES30.glUniform1f(u.uBass, audio.bass)
        if (u.uMid >= 0) GLES30.glUniform1f(u.uMid, audio.mid)
        if (u.uTreble >= 0) GLES30.glUniform1f(u.uTreble, audio.treble)
        if (u.uBassAtt >= 0) GLES30.glUniform1f(u.uBassAtt, audio.bassAtt)
        if (u.uMidAtt >= 0) GLES30.glUniform1f(u.uMidAtt, audio.midAtt)
        if (u.uTrebleAtt >= 0) GLES30.glUniform1f(u.uTrebleAtt, audio.trebleAtt)
        if (u.uRms >= 0) GLES30.glUniform1f(u.uRms, audio.rms)
        if (u.uPeakLeft >= 0) GLES30.glUniform1f(u.uPeakLeft, audio.peakLeft)
        if (u.uPeakRight >= 0) GLES30.glUniform1f(u.uPeakRight, audio.peakRight)
        if (u.uStereoCorrelation >= 0) GLES30.glUniform1f(u.uStereoCorrelation, audio.stereoCorrelation)
        if (u.uAudioActive >= 0) GLES30.glUniform1f(u.uAudioActive, 1f)
        if (u.uAudioSensitivity >= 0) GLES30.glUniform1f(u.uAudioSensitivity, 1f)
        if (u.uBeatSensitivity >= 0) GLES30.glUniform1f(u.uBeatSensitivity, 1f)
        if (u.uBrightness >= 0) GLES30.glUniform1f(u.uBrightness, 1.05f)
    }

    private fun bindPreviewIsfUniforms(
        u: ShaderUniformLocations,
        passIndex: Int,
        passWidth: Float,
        passHeight: Float,
        timeSec: Float,
        frameCount: Int,
        isfDefaults: Map<String, IsfInputValue>,
        pool: ShaderPassFramebufferPool,
        bridge: AudioTextureBridge,
        imgLoader: UserImageTextureLoader,
        imgSizeScratch: FloatArray,
        audioSnapshot: AudioAnalysisSnapshot
    ): Int {
        var nextUnit = 0
        if (u.passIndexLoc >= 0) GLES30.glUniform1i(u.passIndexLoc, passIndex)
        if (u.renderSizeLoc >= 0) GLES30.glUniform2f(u.renderSizeLoc, passWidth, passHeight)
        if (u.isfTimeLoc >= 0) GLES30.glUniform1f(u.isfTimeLoc, timeSec)
        if (u.isfTimeDeltaLoc >= 0) GLES30.glUniform1f(u.isfTimeDeltaLoc, 1f / 60f)
        if (u.isfDateLoc >= 0) GLES30.glUniform4f(u.isfDateLoc, 2026f, 0f, 1f, 43200f)
        if (u.isfFrameIndexLoc >= 0) GLES30.glUniform1i(u.isfFrameIndexLoc, frameCount)
        bindPreviewShadertoyUniforms(u, passWidth, passHeight, timeSec, frameCount, audioSnapshot)

        if (u.uAuralisAudioLoc >= 0 && nextUnit < 16) {
            bridge.bindAudioTexture(nextUnit, ShaderTextureFilter.LINEAR, ShaderTextureWrap.CLAMP)
            GLES30.glUniform1i(u.uAuralisAudioLoc, nextUnit)
            nextUnit++
        }
        for (bound in u.isfInputUniforms) {
            val def = bound.definition
            val value = isfDefaults[def.name] ?: def.defaultValue()
            when (def.type) {
                IsfInputType.FLOAT -> if (bound.uniformLoc >= 0) {
                    val f = (value as? IsfInputValue.FloatValue)?.value ?: def.defaultFloat
                    GLES30.glUniform1f(bound.uniformLoc, f.coerceIn(def.minFloat, def.maxFloat))
                }
                IsfInputType.LONG -> if (bound.uniformLoc >= 0) {
                    val l = (value as? IsfInputValue.LongValue)?.value ?: def.defaultLong
                    GLES30.glUniform1i(bound.uniformLoc, l)
                }
                IsfInputType.BOOL -> if (bound.uniformLoc >= 0) {
                    val b = (value as? IsfInputValue.BoolValue)?.value ?: def.defaultBool
                    GLES30.glUniform1i(bound.uniformLoc, if (b) 1 else 0)
                }
                IsfInputType.POINT_2D -> if (bound.uniformLoc >= 0) {
                    val pt = value as? IsfInputValue.Point2DValue
                    GLES30.glUniform2f(
                        bound.uniformLoc,
                        (pt?.x ?: def.defaultPointX).coerceIn(def.minPointX, def.maxPointX),
                        (pt?.y ?: def.defaultPointY).coerceIn(def.minPointY, def.maxPointY)
                    )
                }
                IsfInputType.COLOR -> if (bound.uniformLoc >= 0) {
                    val c = value as? IsfInputValue.ColorValue
                    GLES30.glUniform4f(
                        bound.uniformLoc,
                        (c?.r ?: def.defaultColorR).coerceIn(0f, 1f),
                        (c?.g ?: def.defaultColorG).coerceIn(0f, 1f),
                        (c?.b ?: def.defaultColorB).coerceIn(0f, 1f),
                        (c?.a ?: def.defaultColorA).coerceIn(0f, 1f)
                    )
                }
                IsfInputType.EVENT -> if (bound.uniformLoc >= 0) {
                    GLES30.glUniform1i(bound.uniformLoc, 0)
                }
                IsfInputType.IMAGE -> if (nextUnit < 16) {
                    bridge.bindProceduralTexture(nextUnit, ShaderTextureFilter.LINEAR, ShaderTextureWrap.REPEAT)
                    if (bound.uniformLoc >= 0) GLES30.glUniform1i(bound.uniformLoc, nextUnit)
                    if (bound.imgSizeLoc >= 0) GLES30.glUniform2f(bound.imgSizeLoc, 128f, 128f)
                    if (bound.imgRectLoc >= 0) GLES30.glUniform4f(bound.imgRectLoc, 0f, 0f, 128f, 128f)
                    if (bound.flipLoc >= 0) GLES30.glUniform1i(bound.flipLoc, 0)
                    nextUnit++
                }
            }
        }
        for (target in u.isfTargetUniforms) {
            if (nextUnit >= 16) break
            val texId = pool.readTextureId(target.slotKey)
            if (texId != 0) {
                bridge.bindExternalTexture(nextUnit, texId, target.filter, target.wrap)
                val tw = pool.bufferWidth(target.slotKey, THUMB_WIDTH).toFloat()
                val th = pool.bufferHeight(target.slotKey, THUMB_HEIGHT).toFloat()
                if (target.samplerLoc >= 0) GLES30.glUniform1i(target.samplerLoc, nextUnit)
                if (target.imgSizeLoc >= 0) GLES30.glUniform2f(target.imgSizeLoc, tw, th)
                if (target.imgRectLoc >= 0) GLES30.glUniform4f(target.imgRectLoc, 0f, 0f, tw, th)
                if (target.flipLoc >= 0) GLES30.glUniform1i(target.flipLoc, 0)
            } else {
                bridge.bindFallbackTexture(nextUnit)
                if (target.samplerLoc >= 0) GLES30.glUniform1i(target.samplerLoc, nextUnit)
            }
            nextUnit++
        }
        return nextUnit
    }

    private fun createSyntheticPreviewAudioSnapshot(): AudioAnalysisSnapshot {
        val snap = AudioAnalysisSnapshot()
        for (i in 0 until AudioAnalysisSnapshot.TEXTURE_BINS) {
            val norm = i / AudioAnalysisSnapshot.TEXTURE_BINS.toFloat()
            val bassPeak = exp(-((norm - 0.10f) * 8f) * ((norm - 0.10f) * 8f)) * 0.72f
            val midPeak = exp(-((norm - 0.38f) * 6f) * ((norm - 0.38f) * 6f)) * 0.48f
            val treblePeak = exp(-((norm - 0.72f) * 7f) * ((norm - 0.72f) * 7f)) * 0.34f
            val spec = (0.08f + bassPeak + midPeak + treblePeak).coerceIn(0f, 1f)
            snap.spectrum512[i] = spec
            snap.smoothedSpectrum512[i] = spec
            val wave = (0.45f * sin(norm * 4f * PI) + 0.22f * sin(norm * 11f * PI)).toFloat()
            snap.waveformMono512[i] = wave
            snap.waveformLeft512[i] = wave
            snap.waveformRight512[i] = (wave * 0.9f)
        }
        snap.bass = 0.56f
        snap.mid = 0.42f
        snap.treble = 0.31f
        snap.bassAtt = 0.52f
        snap.midAtt = 0.39f
        snap.trebleAtt = 0.28f
        snap.rms = 0.44f
        snap.peakLeft = 0.66f
        snap.peakRight = 0.62f
        snap.stereoCorrelation = 0.85f
        snap.isActiveSignal = true
        snap.snapshotRevision = 1L
        return snap
    }

    private fun saveBitmapAtomically(target: File, bitmap: Bitmap): String {
        val parent = target.parentFile ?: diskCacheDir
        parent.mkdirs()
        val tmp = File.createTempFile(".thumb_", ".tmp", parent)
        try {
            FileOutputStream(tmp).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                fos.flush()
            }
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Throwable) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
        return target.absolutePath
    }

    private fun releaseGlResourcesInternal() {
        runCatching {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                if (quadVbo != 0) {
                    val arr = intArrayOf(quadVbo)
                    GLES30.glDeleteBuffers(1, arr, 0)
                    quadVbo = 0
                }
                fboPool?.release()
                audioTextureBridge?.release()
                userImageLoader?.release()
                programManager?.releaseAll()
            }
        }
        fboPool = null
        audioTextureBridge = null
        userImageLoader = null
        programManager = null
        quadVerticesBuffer = null
        readPixelsBuffer = null

        runCatching {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
            }
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }

    companion object {
        private const val TAG = "ShaderThumbnailManager"
        const val THUMB_WIDTH = 256
        const val THUMB_HEIGHT = 144
    }
}

package com.auralis.audio.ui.components

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.UUID

/**
 * Lifecycle-aware Compose host for Auralis's OpenGL ES 3.0 visualizers (Auralis Visual Engine and
 * Dual-Mode Oscilloscopes) using a single [GLSurfaceView]. Properly pauses/resumes GL rendering
 * with the Android lifecycle, respects `keepScreenOn`, and forwards touch coordinates.
 */
@Composable
fun VisualizerSurfaceView(
    renderer: GLSurfaceView.Renderer,
    keepScreenOn: Boolean,
    isEnabled: Boolean = true,
    onTouchInput: (normalizedX: Float, normalizedY: Float, isPressed: Boolean) -> Unit,
    onTapSurface: () -> Unit = {},
    onSurfaceActiveChanged: (surfaceToken: String, active: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val surfaceToken = remember { UUID.randomUUID().toString() }
    val latestSurfaceCallback by rememberUpdatedState(onSurfaceActiveChanged)

    val supportsGlEs3 = remember(context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.deviceConfigurationInfo?.reqGlEsVersion?.let { it >= 0x30000 } ?: true
    }

    if (!supportsGlEs3) {
        DisposableEffect(surfaceToken) {
            latestSurfaceCallback(surfaceToken, false)
            onDispose {
                latestSurfaceCallback(surfaceToken, false)
            }
        }
        Box(
            modifier = modifier
                .background(Color(0xFF0A0D12))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "OpenGL ES 3.0 is required for visualization rendering on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB3C2D6),
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val glSurfaceView = remember(renderer) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, glSurfaceView, surfaceToken) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    glSurfaceView.onResume()
                    latestSurfaceCallback(surfaceToken, true)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    latestSurfaceCallback(surfaceToken, false)
                    glSurfaceView.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            latestSurfaceCallback(surfaceToken, false)
            lifecycleOwner.lifecycle.removeObserver(observer)
            glSurfaceView.onPause()
        }
    }

    AndroidView(
        factory = {
            var downTime = 0L
            var movedDist = 0f
            var downX = 0f
            var downY = 0f

            glSurfaceView.setOnTouchListener { view, event ->
                val w = view.width.coerceAtLeast(1).toFloat()
                val h = view.height.coerceAtLeast(1).toFloat()
                val nx = (event.x / w).coerceIn(0f, 1f)
                val ny = (event.y / h).coerceIn(0f, 1f)

                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downTime = event.eventTime
                        downX = event.x
                        downY = event.y
                        movedDist = 0f
                        onTouchInput(nx, ny, true)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - downX
                        val dy = event.y - downY
                        movedDist = kotlin.math.hypot(dx, dy)
                        onTouchInput(nx, ny, true)
                    }
                    MotionEvent.ACTION_UP -> {
                        onTouchInput(nx, ny, false)
                        if (movedDist < 24f && (event.eventTime - downTime) < 300L) {
                            onTapSurface()
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        onTouchInput(nx, ny, false)
                    }
                }
                true
            }
            glSurfaceView
        },
        update = { view ->
            view.keepScreenOn = keepScreenOn
            val targetMode = if (isEnabled) {
                GLSurfaceView.RENDERMODE_CONTINUOUSLY
            } else {
                GLSurfaceView.RENDERMODE_WHEN_DIRTY
            }
            if (view.renderMode != targetMode) {
                view.renderMode = targetMode
                if (!isEnabled) {
                    view.requestRender()
                }
            }
        },
        modifier = modifier
    )
}

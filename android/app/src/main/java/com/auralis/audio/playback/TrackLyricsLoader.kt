package com.auralis.audio.playback

import android.content.Context
import android.net.Uri
import com.auralis.audio.domain.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class TrackLyricsResult(
    val lines: List<String>,
    val sourceLabel: String?
)

/**
 * Loads offline lyrics when available alongside local audio files (`.lrc` or `.txt` sidecar files
 * in the same folder with matching base filename). Never fabricates placeholder lyrics.
 */
object TrackLyricsLoader {

    private val lrcTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:\.\d{1,3})?]""")
    private val lrcTagRegex = Regex("""^\[[a-zA-Z]{2,}:.*]$""")

    suspend fun loadLyricsForTrack(context: Context, track: AudioTrack?): TrackLyricsResult =
        withContext(Dispatchers.IO) {
            if (track == null) return@withContext TrackLyricsResult(emptyList(), null)

            // 1. Check matching sidecar .lrc / .txt file in folderPath when available
            val baseCandidates = buildBaseFileNames(track)
            if (track.folderPath.isNotBlank()) {
                val folder = File(track.folderPath)
                if (folder.exists() && folder.isDirectory) {
                    for (base in baseCandidates) {
                        for (ext in listOf("lrc", "txt")) {
                            val sidecar = File(folder, "$base.$ext")
                            if (sidecar.exists() && sidecar.canRead() && sidecar.length() in 1L..512_000L) {
                                val parsed = parseLyricsText(sidecar.readText(Charsets.UTF_8))
                                if (parsed.isNotEmpty()) {
                                    return@withContext TrackLyricsResult(parsed, "Sidecar .$ext")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Check file:// URI parent directory if folderPath wasn't populated
            track.contentUri?.let { rawUri ->
                val uri = runCatching { Uri.parse(rawUri) }.getOrNull()
                if (uri?.scheme == "file" && !uri.path.isNullOrBlank()) {
                    val audioFile = File(uri.path!!)
                    val parent = audioFile.parentFile
                    val nameNoExt = audioFile.nameWithoutExtension
                    if (parent != null && parent.exists() && nameNoExt.isNotBlank()) {
                        for (ext in listOf("lrc", "txt")) {
                            val sidecar = File(parent, "$nameNoExt.$ext")
                            if (sidecar.exists() && sidecar.canRead() && sidecar.length() in 1L..512_000L) {
                                val parsed = parseLyricsText(sidecar.readText(Charsets.UTF_8))
                                if (parsed.isNotEmpty()) {
                                    return@withContext TrackLyricsResult(parsed, "Sidecar .$ext")
                                }
                            }
                        }
                    }
                }
            }

            TrackLyricsResult(emptyList(), null)
        }

    private fun buildBaseFileNames(track: AudioTrack): List<String> = buildList {
        val cleanTitle = track.title.trim()
        val cleanArtist = track.artist.trim()
        if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
            add("$cleanArtist - $cleanTitle")
        }
        if (cleanTitle.isNotBlank()) {
            add(cleanTitle)
        }
    }.distinct()

    internal fun parseLyricsText(raw: String): List<String> {
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !lrcTagRegex.matches(it) }
            .map { line -> lrcTimestampRegex.replace(line, "").trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }
}

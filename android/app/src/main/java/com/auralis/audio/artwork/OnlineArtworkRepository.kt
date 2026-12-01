package com.auralis.audio.artwork

import android.graphics.BitmapFactory
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Searches legitimate, publicly documented metadata & album artwork APIs without
 * unauthorized scraping or invented API keys:
 * 1. MusicBrainz API + Cover Art Archive (CC0 / open cover artwork)
 * 2. Apple iTunes Search API (official album metadata & CDN artwork)
 */
class OnlineArtworkRepository {

    companion object {
        private const val USER_AGENT = "AuralisAudio/1.0 (https://auralis.audio)"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_ARTWORK_BYTES = 10 * 1024 * 1024
    }

    suspend fun searchArtwork(
        title: String,
        artist: String,
        album: String
    ): Result<List<OnlineArtworkCandidate>> = withContext(Dispatchers.IO) {
        val cleanArtist = artist.takeUnless { it.equals("Local File", ignoreCase = true) || it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
        val cleanAlbum = album.takeUnless { it.equals("Device Storage", ignoreCase = true) || it.equals("Unknown Album", ignoreCase = true) }.orEmpty()
        val cleanTitle = title.trim()

        val searchQuery = listOf(cleanArtist, cleanAlbum.ifBlank { cleanTitle })
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()

        if (searchQuery.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a song title, artist, or album name to search."))
        }

        coroutineScope {
            val mbDeferred = async { runCatching { queryMusicBrainz(cleanArtist, cleanAlbum, cleanTitle) } }
            val itunesDeferred = async { runCatching { queryItunes(searchQuery) } }

            val mbResult = mbDeferred.await()
            val itunesResult = itunesDeferred.await()

            val combined = buildList {
                mbResult.getOrNull()?.let { addAll(it) }
                itunesResult.getOrNull()?.let { addAll(it) }
            }.distinctBy { it.downloadUrl }

            if (combined.isNotEmpty()) {
                Result.success(combined)
            } else {
                val err = mbResult.exceptionOrNull() ?: itunesResult.exceptionOrNull()
                if (err != null) {
                    Result.failure(IOException("Unable to reach artwork providers: ${err.message ?: "Network error"}"))
                } else {
                    Result.success(emptyList())
                }
            }
        }
    }

    suspend fun downloadArtworkBytes(candidate: OnlineArtworkCandidate): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = openHttpsWithRedirects(
                    urlString = candidate.downloadUrl,
                    acceptHeader = "image/*"
                )
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IOException("Artwork server returned HTTP $code")
                    }
                    val bytes = conn.inputStream.use { input ->
                        val buffer = ByteArray(8192)
                        val out = java.io.ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_ARTWORK_BYTES) {
                                throw IOException("Artwork image exceeds 10 MB limit.")
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toByteArray()
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        throw IOException("Provider returned unsupported or empty image data.")
                    }
                    bytes
                } finally {
                    conn.disconnect()
                }
            }
        }

    private fun queryMusicBrainz(
        artist: String,
        album: String,
        title: String
    ): List<OnlineArtworkCandidate> {
        val luceneParts = buildList {
            if (album.isNotBlank()) add("release:\"${escapeLucene(album)}\"")
            else if (title.isNotBlank()) add("release:\"${escapeLucene(title)}\"")
            if (artist.isNotBlank()) add("artist:\"${escapeLucene(artist)}\"")
        }
        val query = luceneParts.joinToString(" AND ").ifBlank { escapeLucene(title) }
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val releaseUrl = "https://musicbrainz.org/ws/2/release?query=$encoded&fmt=json&limit=12"

        val releaseJson = httpGetText(releaseUrl)
        val root = JSONObject(releaseJson)
        val releases = root.optJSONArray("releases")
        val results = mutableListOf<OnlineArtworkCandidate>()
        val seenReleases = HashSet<String>()

        if (releases != null) {
            for (i in 0 until releases.length()) {
                val rel = releases.optJSONObject(i) ?: continue
                val caa = rel.optJSONObject("cover-art-archive")
                if (caa == null || !caa.optBoolean("front", false)) continue
                val mbid = rel.optString("id").takeIf { it.isNotBlank() } ?: continue
                if (!seenReleases.add(mbid)) continue

                val relTitle = rel.optString("title", "Unknown Release")
                val credits = rel.optJSONArray("artist-credit")
                val creditArtist = if (credits != null && credits.length() > 0) {
                    credits.optJSONObject(0)?.optString("name").orEmpty()
                } else {
                    artist.ifBlank { "Various Artists" }
                }

                results += OnlineArtworkCandidate(
                    id = "caa_rel_$mbid",
                    title = relTitle,
                    artist = creditArtist,
                    album = relTitle,
                    previewUrl = "https://coverartarchive.org/release/$mbid/front-500",
                    downloadUrl = "https://coverartarchive.org/release/$mbid/front-1200",
                    resolutionLabel = "Up to 1200×1200",
                    providerName = "MusicBrainz & Cover Art Archive",
                    licenseAndTermsNote = "Cover Art Archive / MusicBrainz metadata · Attribution preserved",
                    releaseId = mbid
                )
            }
        }

        if (results.isNotEmpty()) return results

        // Fallback to release-group query when release-level cover-art-archive flags are sparse
        val rgParts = buildList {
            if (album.isNotBlank()) add("releasegroup:\"${escapeLucene(album)}\"")
            else if (title.isNotBlank()) add("releasegroup:\"${escapeLucene(title)}\"")
            if (artist.isNotBlank()) add("artist:\"${escapeLucene(artist)}\"")
        }
        val rgQuery = rgParts.joinToString(" AND ").ifBlank { escapeLucene(title) }
        val rgEncoded = URLEncoder.encode(rgQuery, StandardCharsets.UTF_8.name())
        val rgUrl = "https://musicbrainz.org/ws/2/release-group?query=$rgEncoded&fmt=json&limit=6"

        val rgRoot = JSONObject(httpGetText(rgUrl))
        val groups = rgRoot.optJSONArray("release-groups") ?: return emptyList()
        for (i in 0 until groups.length()) {
            val rg = groups.optJSONObject(i) ?: continue
            val mbid = rg.optString("id").takeIf { it.isNotBlank() } ?: continue
            val rgTitle = rg.optString("title", "Unknown Release")
            val credits = rg.optJSONArray("artist-credit")
            val creditArtist = if (credits != null && credits.length() > 0) {
                credits.optJSONObject(0)?.optString("name").orEmpty()
            } else {
                artist.ifBlank { "Various Artists" }
            }

            results += OnlineArtworkCandidate(
                id = "caa_$mbid",
                title = rgTitle,
                artist = creditArtist,
                album = rgTitle,
                previewUrl = "https://coverartarchive.org/release-group/$mbid/front-500",
                downloadUrl = "https://coverartarchive.org/release-group/$mbid/front-1200",
                resolutionLabel = "Up to 1200×1200",
                providerName = "MusicBrainz & Cover Art Archive",
                licenseAndTermsNote = "Cover Art Archive / MusicBrainz metadata · Attribution preserved",
                releaseId = mbid
            )
        }
        return results
    }

    private fun queryItunes(term: String): List<OnlineArtworkCandidate> {
        val encoded = URLEncoder.encode(term, StandardCharsets.UTF_8.name())
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=album&limit=8"
        val jsonText = httpGetText(url)
        val root = JSONObject(jsonText)
        val items = root.optJSONArray("results") ?: return emptyList()
        val results = mutableListOf<OnlineArtworkCandidate>()

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val art100 = item.optString("artworkUrl100").takeIf { it.startsWith("https://") } ?: continue
            val preview = art100.replace("100x100bb", "500x500bb")
            val highRes = art100.replace("100x100bb", "1000x1000bb")
            val albumName = item.optString("collectionName", "Album")
            val artistName = item.optString("artistName", "Artist")
            val collectionId = item.optLong("collectionId", i.toLong())

            results += OnlineArtworkCandidate(
                id = "itunes_$collectionId",
                title = albumName,
                artist = artistName,
                album = albumName,
                previewUrl = preview,
                downloadUrl = highRes,
                resolutionLabel = "1000×1000",
                providerName = "Apple iTunes Search API",
                licenseAndTermsNote = "Artwork provided via official iTunes Search API · Personal offline cache",
                releaseId = collectionId.toString()
            )
        }
        return results
    }

    private fun httpGetText(urlString: String): String {
        val conn = openHttpsWithRedirects(
            urlString = urlString,
            acceptHeader = "application/json"
        )
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code from metadata provider")
            }
            conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openHttpsWithRedirects(
        urlString: String,
        acceptHeader: String,
        maxRedirects: Int = 4
    ): HttpURLConnection {
        var currentUrl = URL(urlString)
        repeat(maxRedirects + 1) {
            require(currentUrl.protocol.equals("https", ignoreCase = true)) {
                "Only HTTPS artwork URLs are permitted."
            }
            val conn = (currentUrl.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", acceptHeader)
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect response missing Location header.")
                }
                currentUrl = URL(currentUrl, location)
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects from artwork provider.")
    }

    internal fun escapeLucene(value: String): String =
        value.replace(Regex("([+\\-!(){}\\[\\]^\"~*?:\\\\/])"), "\\\\$1").trim()
}

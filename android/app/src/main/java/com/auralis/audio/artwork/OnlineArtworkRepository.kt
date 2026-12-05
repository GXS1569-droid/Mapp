package com.auralis.audio.artwork

import android.graphics.BitmapFactory
import com.auralis.audio.artwork.ArtworkMatchingEngine.ArtworkCandidateOrigin
import com.auralis.audio.artwork.ArtworkMatchingEngine.ArtworkQuery
import com.auralis.audio.artwork.ArtworkMatchingEngine.ArtworkSearchResult
import com.auralis.audio.artwork.ArtworkMatchingEngine.RawArtworkCandidate
import com.auralis.audio.domain.model.ArtworkMatchTier
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Multi-source album artwork discovery repository using legitimate, publicly documented metadata APIs
 * with deterministic metadata scoring, false-positive filtering, and cross-provider deduplication.
 *
 * Source priority & policy compliance:
 * 1. Embedded / local artwork is resolved first offline by [AlbumArtworkManager].
 * 2. MusicBrainz Web Service v2 (`/ws/2/release`, `/ws/2/release-group`, `/ws/2/recording`)
 *    paired with Cover Art Archive (`front-500` preview / `front-1200` download), honoring a
 *    descriptive `User-Agent` and `>= 1,100 ms` rate-limit spacing between MusicBrainz requests.
 * 3. Apple iTunes Search API (`entity=album` and `entity=song`) for fast track-to-album / OST
 *    resolution and high-resolution official CDN artwork (`1000x1000bb`).
 * 4. Manual local image selection is handled via Android SAF picker without network access.
 *
 * Explicitly excluded sources:
 * - Spotify Web API artwork is excluded without an authorized user/app integration and is not
 *   scraped or cached in violation of Spotify Developer Policy.
 * - YouTube thumbnails are never scraped or substituted as official album artwork.
 */
class OnlineArtworkRepository(
    private val httpGetTextOverride: ((url: String, accept: String) -> String)? = null,
    private val mbMinIntervalMs: Long = DEFAULT_MUSICBRAINZ_MIN_INTERVAL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sleepFn: suspend (Long) -> Unit = { delay(it) }
) {

    companion object {
        const val USER_AGENT = "AuralisAudio/1.0 (https://auralis.audio)"
        const val DEFAULT_MUSICBRAINZ_MIN_INTERVAL_MS = 1_100L
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_ARTWORK_BYTES = 10 * 1024 * 1024
        private const val PROVIDER_MUSICBRAINZ = "MusicBrainz & Cover Art Archive"
        private const val PROVIDER_ITUNES = "Apple iTunes Search API"
    }

    private val musicBrainzRateMutex = Mutex()
    private var lastMusicBrainzRequestMs: Long = -1L

    suspend fun searchArtwork(
        title: String,
        artist: String,
        album: String
    ): Result<List<OnlineArtworkCandidate>> =
        searchArtworkRanked(title, artist, album).map { it.confidentMatches }

    suspend fun searchArtworkRanked(
        title: String,
        artist: String,
        album: String
    ): Result<ArtworkSearchResult> = withContext(Dispatchers.IO) {
        val query = ArtworkQuery(
            rawTitle = title,
            rawArtist = artist,
            rawAlbum = album
        )
        if (!query.isSearchable) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter a song title, artist, or album name to search.")
            )
        }

        coroutineScope {
            val mbDeferred = async {
                runCatching { queryMusicBrainzPipeline(query) }
            }
            val itunesDeferred = async {
                runCatching { queryItunesPipeline(query) }
            }

            val mbResult = mbDeferred.await()
            val itunesResult = itunesDeferred.await()

            val rawCandidates = buildList {
                mbResult.getOrNull()?.let { addAll(it) }
                itunesResult.getOrNull()?.let { addAll(it) }
            }

            val providerErrors = buildList {
                mbResult.exceptionOrNull()?.let { add("MusicBrainz: ${it.message ?: "Request failed"}") }
                itunesResult.exceptionOrNull()?.let { add("Apple iTunes: ${it.message ?: "Request failed"}") }
            }

            if (rawCandidates.isEmpty() && mbResult.isFailure && itunesResult.isFailure) {
                val rootErr = mbResult.exceptionOrNull() ?: itunesResult.exceptionOrNull()
                return@coroutineScope Result.failure(
                    IOException("Unable to reach artwork providers: ${rootErr?.message ?: "Network error"}")
                )
            }

            val ranked = ArtworkMatchingEngine.evaluateAndRank(query, rawCandidates)
                .copy(providerErrors = providerErrors)
            Result.success(ranked)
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
                    val contentType = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
                    if (contentType.isNotBlank() &&
                        !contentType.startsWith("image/") &&
                        !contentType.startsWith("application/octet-stream")
                    ) {
                        throw IOException("Unexpected artwork content type: $contentType")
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

    private suspend fun queryMusicBrainzPipeline(query: ArtworkQuery): List<RawArtworkCandidate> {
        val collected = mutableListOf<RawArtworkCandidate>()
        var lastError: Throwable? = null

        if (query.hasAlbum) {
            runCatching { queryMusicBrainzReleases(query) }
                .onSuccess { collected += it }
                .onFailure { lastError = it }

            val preliminary = ArtworkMatchingEngine.evaluateAndRank(query, collected)
            if (preliminary.confidentMatches.isEmpty()) {
                runCatching { queryMusicBrainzReleaseGroups(query) }
                    .onSuccess { collected += it }
                    .onFailure { if (lastError == null) lastError = it }
            }

            val afterReleaseGroup = ArtworkMatchingEngine.evaluateAndRank(query, collected)
            if (query.hasTitle && afterReleaseGroup.confidentMatches.none { it.matchTier == ArtworkMatchTier.STRONG }) {
                runCatching { queryMusicBrainzRecordings(query) }
                    .onSuccess { collected += it }
                    .onFailure { if (lastError == null) lastError = it }
            }
        } else {
            if (query.hasTitle) {
                runCatching { queryMusicBrainzRecordings(query) }
                    .onSuccess { collected += it }
                    .onFailure { lastError = it }
            }
            val afterRecordings = ArtworkMatchingEngine.evaluateAndRank(query, collected)
            if (afterRecordings.confidentMatches.isEmpty()) {
                runCatching { queryMusicBrainzReleases(query) }
                    .onSuccess { collected += it }
                    .onFailure { if (lastError == null) lastError = it }
            }
        }

        if (collected.isEmpty() && lastError != null) {
            throw lastError!!
        }
        return collected
    }

    private suspend fun queryMusicBrainzReleases(query: ArtworkQuery): List<RawArtworkCandidate> {
        val luceneParts = buildList {
            if (query.hasAlbum) add("release:\"${escapeLucene(query.cleanAlbum)}\"")
            else if (query.hasTitle) add("release:\"${escapeLucene(query.cleanTitle)}\"")
            if (query.hasArtist) add("artist:\"${escapeLucene(query.cleanArtist)}\"")
        }
        val luceneQuery = luceneParts.joinToString(" AND ").ifBlank { escapeLucene(query.cleanTitle) }
        val encoded = URLEncoder.encode(luceneQuery, StandardCharsets.UTF_8.name())
        val releaseUrl = "https://musicbrainz.org/ws/2/release?query=$encoded&fmt=json&limit=12"
        val json = fetchMusicBrainzJson(releaseUrl)
        return parseMusicBrainzReleasesJson(json, fallbackArtist = query.cleanArtist)
    }

    private suspend fun queryMusicBrainzReleaseGroups(query: ArtworkQuery): List<RawArtworkCandidate> {
        val rgParts = buildList {
            if (query.hasAlbum) add("releasegroup:\"${escapeLucene(query.cleanAlbum)}\"")
            else if (query.hasTitle) add("releasegroup:\"${escapeLucene(query.cleanTitle)}\"")
            if (query.hasArtist) add("artist:\"${escapeLucene(query.cleanArtist)}\"")
        }
        val rgQuery = rgParts.joinToString(" AND ").ifBlank { escapeLucene(query.cleanTitle) }
        val rgEncoded = URLEncoder.encode(rgQuery, StandardCharsets.UTF_8.name())
        val rgUrl = "https://musicbrainz.org/ws/2/release-group?query=$rgEncoded&fmt=json&limit=8"
        val json = fetchMusicBrainzJson(rgUrl)
        return parseMusicBrainzReleaseGroupsJson(json, fallbackArtist = query.cleanArtist)
    }

    private suspend fun queryMusicBrainzRecordings(query: ArtworkQuery): List<RawArtworkCandidate> {
        if (!query.hasTitle) return emptyList()
        val recParts = buildList {
            add("recording:\"${escapeLucene(query.cleanTitle)}\"")
            if (query.hasArtist) add("artist:\"${escapeLucene(query.cleanArtist)}\"")
        }
        val recQuery = recParts.joinToString(" AND ")
        val recEncoded = URLEncoder.encode(recQuery, StandardCharsets.UTF_8.name())
        val recUrl = "https://musicbrainz.org/ws/2/recording?query=$recEncoded&fmt=json&limit=10"
        val json = fetchMusicBrainzJson(recUrl)
        return parseMusicBrainzRecordingsJson(json, fallbackArtist = query.cleanArtist)
    }

    private suspend fun queryItunesPipeline(query: ArtworkQuery): List<RawArtworkCandidate> {
        val rawList = mutableListOf<RawArtworkCandidate>()
        var lastError: Throwable? = null

        val albumTerm = when {
            query.hasAlbum && query.hasArtist -> "${query.cleanArtist} ${query.cleanAlbum}"
            query.hasAlbum -> query.cleanAlbum
            query.hasArtist && query.hasTitle -> "${query.cleanArtist} ${query.cleanTitle}"
            else -> query.cleanTitle.ifBlank { query.cleanArtist }
        }.trim()

        if (albumTerm.isNotBlank() && (query.hasAlbum || !query.hasTitle)) {
            runCatching { queryItunesEntity(albumTerm, entity = "album", limit = 10) }
                .onSuccess { rawList += it }
                .onFailure { lastError = it }
        }

        if (query.hasTitle) {
            val songTerm = buildList {
                if (query.hasArtist) add(query.cleanArtist)
                add(query.cleanTitle)
                if (query.hasAlbum) add(query.cleanAlbum)
            }.joinToString(" ").trim()
            if (songTerm.isNotBlank()) {
                runCatching { queryItunesEntity(songTerm, entity = "song", limit = 12) }
                    .onSuccess { rawList += it }
                    .onFailure { if (lastError == null) lastError = it }
            }
        } else if (rawList.isEmpty() && albumTerm.isNotBlank()) {
            runCatching { queryItunesEntity(albumTerm, entity = "album", limit = 10) }
                .onSuccess { rawList += it }
                .onFailure { if (lastError == null) lastError = it }
        }

        if (rawList.isEmpty() && lastError != null) {
            throw lastError!!
        }
        return rawList
    }

    private fun queryItunesEntity(term: String, entity: String, limit: Int): List<RawArtworkCandidate> {
        val encoded = URLEncoder.encode(term, StandardCharsets.UTF_8.name())
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=$entity&limit=$limit"
        val jsonText = fetchHttpText(url, "application/json")
        return parseItunesResponseJson(jsonText, entity = entity)
    }

    internal suspend fun fetchMusicBrainzJson(url: String): String {
        musicBrainzRateMutex.withLock {
            val now = clockMs()
            if (lastMusicBrainzRequestMs >= 0L && mbMinIntervalMs > 0L) {
                val elapsed = now - lastMusicBrainzRequestMs
                if (elapsed < mbMinIntervalMs) {
                    sleepFn(mbMinIntervalMs - elapsed)
                }
            }
            val result = fetchHttpText(url, "application/json")
            lastMusicBrainzRequestMs = clockMs()
            return result
        }
    }

    internal fun parseMusicBrainzReleasesJson(
        rawJson: String,
        fallbackArtist: String = ""
    ): List<RawArtworkCandidate> {
        val root = ArtworkJsonParser.parseObject(rawJson) ?: return emptyList()
        val releases = root.jsonArray("releases") ?: return emptyList()
        val results = mutableListOf<RawArtworkCandidate>()
        val seenReleases = HashSet<String>()

        for (item in releases) {
            val rel = item as? Map<*, *> ?: continue
            val caa = rel.jsonObject("cover-art-archive") ?: continue
            if (!caa.jsonBoolean("front", false)) continue
            val mbid = rel.jsonString("id").takeIf { it.isNotBlank() } ?: continue
            if (!seenReleases.add(mbid)) continue

            val relTitle = rel.jsonString("title", "Unknown Release")
            val creditArtist = extractArtistCredit(rel.jsonArray("artist-credit"), fallbackArtist)
            val rg = rel.jsonObject("release-group")
            val rgId = rg?.jsonString("id")?.takeIf { it.isNotBlank() }
            val rgPrimaryType = rg?.jsonString("primary-type").orEmpty()
            val rgSecondaryTypes = rg?.jsonArray("secondary-types")
                ?.mapNotNull { it as? String }
                .orEmpty()
            val secondaryLabel = rgSecondaryTypes.firstOrNull().orEmpty()
            val isCompilation = rgSecondaryTypes.any {
                it.equals("Compilation", ignoreCase = true) || it.equals("Soundtrack", ignoreCase = true)
            } || creditArtist.equals("Various Artists", ignoreCase = true)

            results += RawArtworkCandidate(
                candidate = OnlineArtworkCandidate(
                    id = "caa_rel_$mbid",
                    title = relTitle,
                    artist = creditArtist,
                    album = relTitle,
                    previewUrl = "https://coverartarchive.org/release/$mbid/front-500",
                    downloadUrl = "https://coverartarchive.org/release/$mbid/front-1200",
                    resolutionLabel = "Up to 1200×1200",
                    providerName = PROVIDER_MUSICBRAINZ,
                    licenseAndTermsNote = "Cover Art Archive / MusicBrainz metadata · Attribution preserved",
                    releaseId = mbid,
                    releaseGroupId = rgId,
                    isCompilation = isCompilation
                ),
                origin = ArtworkCandidateOrigin.RELEASE,
                releaseType = secondaryLabel.ifBlank { rgPrimaryType },
                isCompilationRelease = isCompilation,
                resolutionPx = 1200
            )
        }
        return results
    }

    internal fun parseMusicBrainzReleaseGroupsJson(
        rawJson: String,
        fallbackArtist: String = ""
    ): List<RawArtworkCandidate> {
        val root = ArtworkJsonParser.parseObject(rawJson) ?: return emptyList()
        val groups = root.jsonArray("release-groups") ?: return emptyList()
        val results = mutableListOf<RawArtworkCandidate>()
        val seenGroups = HashSet<String>()

        for (item in groups) {
            val rg = item as? Map<*, *> ?: continue
            val mbid = rg.jsonString("id").takeIf { it.isNotBlank() } ?: continue
            if (!seenGroups.add(mbid)) continue

            val rgTitle = rg.jsonString("title", "Unknown Release")
            val creditArtist = extractArtistCredit(rg.jsonArray("artist-credit"), fallbackArtist)
            val primaryType = rg.jsonString("primary-type")
            val secondaryTypes = rg.jsonArray("secondary-types")
                ?.mapNotNull { it as? String }
                .orEmpty()
            val isCompilation = secondaryTypes.any {
                it.equals("Compilation", ignoreCase = true) || it.equals("Soundtrack", ignoreCase = true)
            } || creditArtist.equals("Various Artists", ignoreCase = true)

            results += RawArtworkCandidate(
                candidate = OnlineArtworkCandidate(
                    id = "caa_rg_$mbid",
                    title = rgTitle,
                    artist = creditArtist,
                    album = rgTitle,
                    previewUrl = "https://coverartarchive.org/release-group/$mbid/front-500",
                    downloadUrl = "https://coverartarchive.org/release-group/$mbid/front-1200",
                    resolutionLabel = "Up to 1200×1200",
                    providerName = PROVIDER_MUSICBRAINZ,
                    licenseAndTermsNote = "Cover Art Archive / MusicBrainz metadata · Attribution preserved",
                    releaseId = null,
                    releaseGroupId = mbid,
                    isCompilation = isCompilation
                ),
                origin = ArtworkCandidateOrigin.RELEASE_GROUP,
                releaseType = secondaryTypes.firstOrNull().orEmpty().ifBlank { primaryType },
                isCompilationRelease = isCompilation,
                resolutionPx = 1200
            )
        }
        return results
    }

    internal fun parseMusicBrainzRecordingsJson(
        rawJson: String,
        fallbackArtist: String = ""
    ): List<RawArtworkCandidate> {
        val root = ArtworkJsonParser.parseObject(rawJson) ?: return emptyList()
        val recordings = root.jsonArray("recordings") ?: return emptyList()
        val results = mutableListOf<RawArtworkCandidate>()
        val seenReleaseIds = HashSet<String>()

        for (item in recordings) {
            val rec = item as? Map<*, *> ?: continue
            val recTitle = rec.jsonString("title").takeIf { it.isNotBlank() } ?: continue
            val recArtist = extractArtistCredit(rec.jsonArray("artist-credit"), fallbackArtist)
            val releases = rec.jsonArray("releases") ?: continue

            for (relItem in releases) {
                val rel = relItem as? Map<*, *> ?: continue
                val relId = rel.jsonString("id").takeIf { it.isNotBlank() } ?: continue
                if (!seenReleaseIds.add(relId)) continue

                val relTitle = rel.jsonString("title").takeIf { it.isNotBlank() } ?: continue
                val rg = rel.jsonObject("release-group")
                val rgId = rg?.jsonString("id")?.takeIf { it.isNotBlank() }
                val rgPrimary = rg?.jsonString("primary-type").orEmpty()
                val rgSecondary = rg?.jsonArray("secondary-types")
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                val relAlbumArtist = extractArtistCredit(rel.jsonArray("artist-credit"), "")
                val isCompilation = rgSecondary.any {
                    it.equals("Compilation", ignoreCase = true) || it.equals("Soundtrack", ignoreCase = true)
                } || relAlbumArtist.equals("Various Artists", ignoreCase = true)

                results += RawArtworkCandidate(
                    candidate = OnlineArtworkCandidate(
                        id = "caa_rec_rel_$relId",
                        title = recTitle,
                        artist = recArtist,
                        album = relTitle,
                        previewUrl = "https://coverartarchive.org/release/$relId/front-500",
                        downloadUrl = "https://coverartarchive.org/release/$relId/front-1200",
                        resolutionLabel = "Up to 1200×1200",
                        providerName = PROVIDER_MUSICBRAINZ,
                        licenseAndTermsNote = "Cover Art Archive / MusicBrainz metadata · Attribution preserved",
                        releaseId = relId,
                        releaseGroupId = rgId,
                        isCompilation = isCompilation
                    ),
                    origin = ArtworkCandidateOrigin.RECORDING_TRACK,
                    matchedTrackTitle = recTitle,
                    albumArtist = relAlbumArtist,
                    releaseType = rgSecondary.firstOrNull().orEmpty().ifBlank { rgPrimary },
                    isCompilationRelease = isCompilation,
                    resolutionPx = 1200
                )
            }
        }
        return results
    }

    internal fun parseItunesResponseJson(
        rawJson: String,
        entity: String
    ): List<RawArtworkCandidate> {
        val root = ArtworkJsonParser.parseObject(rawJson) ?: return emptyList()
        val items = root.jsonArray("results") ?: return emptyList()
        val results = mutableListOf<RawArtworkCandidate>()

        for ((index, entry) in items.withIndex()) {
            val item = entry as? Map<*, *> ?: continue
            val artUrl = item.jsonString("artworkUrl100")
                .ifBlank { item.jsonString("artworkUrl60") }
                .takeIf { it.startsWith("https://") } ?: continue

            val preview = artUrl
                .replace("100x100bb", "500x500bb")
                .replace("60x60bb", "500x500bb")
            val highRes = artUrl
                .replace("100x100bb", "1000x1000bb")
                .replace("60x60bb", "1000x1000bb")

            val albumName = item.jsonString("collectionName").ifBlank { item.jsonString("trackName", "Album") }
            val artistName = item.jsonString("artistName", "Artist")
            val albumArtist = item.jsonString("collectionArtistName")
            val trackName = item.jsonString("trackName")
            val collectionId = item.jsonLong("collectionId", index.toLong())
            val collectionType = item.jsonString("collectionType")
            val isSongEntity = entity == "song" || item.jsonString("wrapperType") == "track"
            val isCompilation = collectionType.equals("Compilation", ignoreCase = true) ||
                albumArtist.equals("Various Artists", ignoreCase = true) ||
                albumName.contains("Soundtrack", ignoreCase = true) ||
                albumName.contains("Motion Picture", ignoreCase = true)

            results += RawArtworkCandidate(
                candidate = OnlineArtworkCandidate(
                    id = if (isSongEntity && trackName.isNotBlank()) {
                        "itunes_song_${collectionId}_${index}"
                    } else {
                        "itunes_alb_$collectionId"
                    },
                    title = if (isSongEntity && trackName.isNotBlank()) trackName else albumName,
                    artist = artistName,
                    album = albumName,
                    previewUrl = preview,
                    downloadUrl = highRes,
                    resolutionLabel = "1000×1000",
                    providerName = PROVIDER_ITUNES,
                    licenseAndTermsNote = "Artwork provided via official iTunes Search API · Personal offline cache",
                    releaseId = null,
                    releaseGroupId = null,
                    isCompilation = isCompilation
                ),
                origin = if (isSongEntity) ArtworkCandidateOrigin.RECORDING_TRACK else ArtworkCandidateOrigin.RELEASE,
                matchedTrackTitle = if (isSongEntity) trackName else "",
                albumArtist = albumArtist,
                releaseType = collectionType,
                isCompilationRelease = isCompilation,
                resolutionPx = 1000
            )
        }
        return results
    }

    private fun extractArtistCredit(credits: List<*>?, fallback: String): String {
        if (credits.isNullOrEmpty()) return fallback.ifBlank { "Various Artists" }
        val built = buildString {
            for (creditItem in credits) {
                val credit = creditItem as? Map<*, *> ?: continue
                val name = credit.jsonString("name")
                    .ifBlank { credit.jsonObject("artist")?.jsonString("name").orEmpty() }
                if (name.isBlank()) continue
                append(name)
                val joinPhrase = credit.jsonString("joinphrase")
                if (joinPhrase.isNotBlank()) append(joinPhrase)
            }
        }.trim()
        return built.ifBlank { fallback.ifBlank { "Various Artists" } }
    }

    private fun fetchHttpText(urlString: String, acceptHeader: String): String {
        httpGetTextOverride?.let { return it(urlString, acceptHeader) }
        val conn = openHttpsWithRedirects(
            urlString = urlString,
            acceptHeader = acceptHeader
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

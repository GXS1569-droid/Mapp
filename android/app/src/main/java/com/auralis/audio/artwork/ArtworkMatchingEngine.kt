package com.auralis.audio.artwork

import com.auralis.audio.domain.model.ArtworkMatchTier
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin metadata normalization, confidence scoring, false-positive filtering,
 * and cross-provider deduplication engine for album artwork discovery.
 *
 * Designed without Android framework or `org.json` dependencies so JVM unit tests
 * execute deterministically without runtime stubs.
 */
object ArtworkMatchingEngine {

    private val PLACEHOLDER_VALUES = setOf(
        "local file",
        "device storage",
        "unknown artist",
        "unknown album",
        "unknown track",
        "unknown title",
        "unknown release",
        "unknown",
        "<unknown>",
        "n/a",
        "none"
    )

    private val COMPILATION_ARTIST_MARKERS = setOf(
        "various artists",
        "various",
        "va",
        "v/a",
        "soundtrack",
        "original soundtrack"
    )

    private val EDITION_BRACKET_REGEX = Regex(
        "\\(([^)]*(?:deluxe|remaster(?:ed)?|anniversary|expanded|bonus|edition|version|ost|soundtrack|motion picture|live|acoustic|explicit|clean|feat\\.?|ft\\.?|single|ep)[^)]*)\\)|" +
            "\\[([^\\]]*(?:deluxe|remaster(?:ed)?|anniversary|expanded|bonus|edition|version|ost|soundtrack|motion picture|live|acoustic|explicit|clean|feat\\.?|ft\\.?|single|ep)[^\\]]*)\\]",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_EDITION_REGEX = Regex(
        "\\s*[-–—:]\\s*(?:single|ep|deluxe(?:\\s+edition)?|remaster(?:ed)?(?:\\s+\\d{4})?|original\\s+(?:motion\\s+picture\\s+)?soundtrack|soundtrack|ost|live|bonus\\s+track\\s+edition)\\s*$",
        RegexOption.IGNORE_CASE
    )

    private val FEAT_SUFFIX_REGEX = Regex(
        "\\s+(?:feat\\.?|ft\\.?|featuring)\\s+.*$",
        RegexOption.IGNORE_CASE
    )

    private val STOP_TOKENS = setOf(
        "the", "a", "an", "of", "and", "or",
        "ost", "original", "motion", "picture", "soundtrack", "score",
        "deluxe", "edition", "remastered", "remaster", "expanded", "version",
        "single", "ep", "bonus", "track", "tracks", "feat", "ft", "featuring"
    )

    data class ArtworkQuery(
        val rawTitle: String,
        val rawArtist: String,
        val rawAlbum: String
    ) {
        val cleanTitle: String = sanitizeMetadataField(rawTitle)
        val cleanArtist: String = sanitizeMetadataField(rawArtist)
        val cleanAlbum: String = sanitizeMetadataField(rawAlbum)

        val hasTitle: Boolean get() = cleanTitle.isNotBlank()
        val hasArtist: Boolean get() = cleanArtist.isNotBlank()
        val hasAlbum: Boolean get() = cleanAlbum.isNotBlank()
        val isSearchable: Boolean get() = hasTitle || hasArtist || hasAlbum
    }

    enum class ArtworkCandidateOrigin {
        RELEASE,
        RELEASE_GROUP,
        RECORDING_TRACK
    }

    data class RawArtworkCandidate(
        val candidate: OnlineArtworkCandidate,
        val origin: ArtworkCandidateOrigin,
        val matchedTrackTitle: String = "",
        val albumArtist: String = "",
        val releaseType: String = "",
        val isCompilationRelease: Boolean = false,
        val resolutionPx: Int = 0
    )

    data class ArtworkSearchResult(
        val confidentMatches: List<OnlineArtworkCandidate>,
        val weakMatches: List<OnlineArtworkCandidate>,
        val providerErrors: List<String> = emptyList()
    ) {
        val allDisplayed: List<OnlineArtworkCandidate>
            get() = confidentMatches + weakMatches
    }

    internal data class ScoredArtworkCandidate(
        val candidate: OnlineArtworkCandidate,
        val raw: RawArtworkCandidate,
        val artistSimilarity: Double,
        val albumSimilarity: Double,
        val trackSimilarity: Double
    )

    fun sanitizeMetadataField(value: String?): String {
        val trimmed = value.orEmpty().trim().replace(Regex("\\s+"), " ")
        if (trimmed.isBlank()) return ""
        return if (trimmed.lowercase(Locale.ROOT) in PLACEHOLDER_VALUES) "" else trimmed
    }

    fun normalizeBasic(value: String): String {
        if (value.isBlank()) return ""
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        val noDiacritics = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noDiacritics
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace("+", " and ")
            .replace(Regex("['’`\"]"), "")
            .replace(Regex("[^\\p{L}\\p{Nd}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    fun normalizeCore(value: String): String {
        if (value.isBlank()) return ""
        val stripped = value
            .replace(EDITION_BRACKET_REGEX, " ")
            .replace(TRAILING_EDITION_REGEX, " ")
            .replace(FEAT_SUFFIX_REGEX, " ")
        val core = normalizeBasic(stripped)
        return core.ifBlank { normalizeBasic(value) }
    }

    internal fun tokenizeMeaningful(value: String): Set<String> {
        val tokens = normalizeCore(value)
            .split(' ')
            .filter { it.isNotBlank() }
        val filtered = tokens.filterNot { it in STOP_TOKENS || it.length == 1 && !it[0].isDigit() }.toSet()
        return filtered.ifEmpty { tokens.toSet() }
    }

    fun textSimilarity(expectedRaw: String, candidateRaw: String): Double {
        val expClean = sanitizeMetadataField(expectedRaw)
        val candClean = sanitizeMetadataField(candidateRaw)
        if (expClean.isBlank() || candClean.isBlank()) return 0.0

        val expBasic = normalizeBasic(expClean)
        val candBasic = normalizeBasic(candClean)
        if (expBasic.isBlank() || candBasic.isBlank()) return 0.0
        if (expBasic == candBasic) return 1.0

        val expCore = normalizeCore(expClean)
        val candCore = normalizeCore(candClean)
        if (expCore.isNotBlank() && expCore == candCore) return 0.98

        val expTokens = tokenizeMeaningful(expClean)
        val candTokens = tokenizeMeaningful(candClean)
        val intersectionCount = expTokens.intersect(candTokens).size
        val minTokenCount = min(expTokens.size, candTokens.size).coerceAtLeast(1)
        val maxTokenCount = max(expTokens.size, candTokens.size).coerceAtLeast(1)
        val tokenContainment = intersectionCount.toDouble() / minTokenCount.toDouble()
        val tokenJaccard = intersectionCount.toDouble() / expTokens.union(candTokens).size.coerceAtLeast(1).toDouble()

        val containmentBonus = if (
            expCore.length >= 4 &&
            candCore.length >= 4 &&
            (expCore.contains(candCore) || candCore.contains(expCore)) &&
            tokenContainment >= 0.75
        ) {
            0.84 + 0.12 * (min(expCore.length, candCore.length).toDouble() / max(expCore.length, candCore.length).toDouble())
        } else {
            0.0
        }

        val lev = levenshteinSimilarity(expCore, candCore)
        val tokenOverlapWeighted = 0.65 * tokenJaccard + 0.35 * (intersectionCount.toDouble() / maxTokenCount.toDouble())
        return max(containmentBonus, max(tokenOverlapWeighted * 0.96, lev)).coerceIn(0.0, 1.0)
    }

    internal fun artistSimilarity(expectedArtist: String, candidateArtist: String, albumArtist: String = ""): Double {
        val exp = sanitizeMetadataField(expectedArtist)
        if (exp.isBlank()) return 0.0

        val candidateParts = buildList {
            if (candidateArtist.isNotBlank()) {
                add(candidateArtist)
                addAll(splitArtistCredits(candidateArtist))
            }
            if (albumArtist.isNotBlank()) {
                add(albumArtist)
                addAll(splitArtistCredits(albumArtist))
            }
        }
        val expectedParts = listOf(exp) + splitArtistCredits(exp)
        var best = 0.0
        for (e in expectedParts) {
            for (c in candidateParts) {
                best = max(best, textSimilarity(e, c))
            }
        }
        return best
    }

    private fun splitArtistCredits(raw: String): List<String> =
        raw.split(Regex("\\s*(?:,|&|/|;|\\bx\\b|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b)\\s*", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }

    private fun isCompilationLike(raw: RawArtworkCandidate): Boolean {
        if (raw.isCompilationRelease) return true
        val normArtist = normalizeBasic(raw.candidate.artist)
        val normAlbumArtist = normalizeBasic(raw.albumArtist)
        val releaseTypeNorm = normalizeBasic(raw.releaseType)
        return normArtist in COMPILATION_ARTIST_MARKERS ||
            normAlbumArtist in COMPILATION_ARTIST_MARKERS ||
            releaseTypeNorm == "compilation" ||
            releaseTypeNorm == "soundtrack"
    }

    private fun isExactSoundtrackName(albumRaw: String): Boolean {
        val lower = albumRaw.lowercase(Locale.ROOT)
        return lower.contains("soundtrack") || lower.contains("motion picture") || lower.contains("ost")
    }

    internal fun scoreCandidate(query: ArtworkQuery, raw: RawArtworkCandidate): ScoredArtworkCandidate {
        val cand = raw.candidate
        val compilationLike = isCompilationLike(raw)

        val artistSim = if (query.hasArtist) {
            artistSimilarity(query.cleanArtist, cand.artist, raw.albumArtist)
        } else {
            0.0
        }

        val albumSim = if (query.hasAlbum) {
            textSimilarity(query.cleanAlbum, cand.album)
        } else {
            0.0
        }

        val trackSim = when {
            !query.hasTitle -> 0.0
            raw.matchedTrackTitle.isNotBlank() -> textSimilarity(query.cleanTitle, raw.matchedTrackTitle)
            !query.hasAlbum && raw.origin != ArtworkCandidateOrigin.RECORDING_TRACK ->
                textSimilarity(query.cleanTitle, cand.album)
            else -> 0.0
        }

        val compilationAlbumMatch = compilationLike && query.hasAlbum && albumSim >= 0.72
        val trackRecordingVerified = raw.origin == ArtworkCandidateOrigin.RECORDING_TRACK &&
            query.hasTitle &&
            trackSim >= 0.70 &&
            (!query.hasArtist || artistSim >= 0.60)

        // Gate 1: Reject wrong artist when artist query is supplied unless soundtrack/compilation explicitly verified
        if (query.hasArtist && artistSim < 0.35 && !compilationAlbumMatch) {
            val tier = if ((query.hasAlbum && albumSim >= 0.90) || (query.hasTitle && trackSim >= 0.92)) {
                ArtworkMatchTier.WEAK
            } else {
                ArtworkMatchTier.REJECTED
            }
            val score = if (tier == ArtworkMatchTier.WEAK) 26 else 8
            return ScoredArtworkCandidate(
                candidate = cand.copy(
                    matchTier = tier,
                    matchScore = score,
                    matchReason = "Artist mismatch (${cand.artist.ifBlank { "Unknown" }})",
                    matchedProviders = cand.matchedProviders.ifEmpty { listOf(cand.providerName) },
                    isCompilation = compilationLike
                ),
                raw = raw,
                artistSimilarity = artistSim,
                albumSimilarity = albumSim,
                trackSimilarity = trackSim
            )
        }

        // Gate 2: Reject unrelated non-blank album (fixes "Ambarsariya / Fukrey" -> "Durga The Demon Slayer - Single")
        if (query.hasAlbum && albumSim < 0.42) {
            if (trackRecordingVerified) {
                // Song + artist genuinely appear on a different release (e.g., compilation or greatest hits)
                val score = (52 + (artistSim * 16.0) + (trackSim * 18.0)).toInt().coerceIn(50, 79)
                val tier = if (score >= 62) ArtworkMatchTier.POSSIBLE else ArtworkMatchTier.WEAK
                return ScoredArtworkCandidate(
                    candidate = cand.copy(
                        matchTier = tier,
                        matchScore = score,
                        matchReason = "Matching track on ${cand.album}",
                        matchedProviders = cand.matchedProviders.ifEmpty { listOf(cand.providerName) },
                        isCompilation = compilationLike
                    ),
                    raw = raw,
                    artistSimilarity = artistSim,
                    albumSimilarity = albumSim,
                    trackSimilarity = trackSim
                )
            }
            return ScoredArtworkCandidate(
                candidate = cand.copy(
                    matchTier = ArtworkMatchTier.REJECTED,
                    matchScore = (artistSim * 22.0 + albumSim * 15.0).toInt().coerceIn(0, 35),
                    matchReason = "Album mismatch (${cand.album} ≠ ${query.cleanAlbum})",
                    matchedProviders = cand.matchedProviders.ifEmpty { listOf(cand.providerName) },
                    isCompilation = compilationLike
                ),
                raw = raw,
                artistSimilarity = artistSim,
                albumSimilarity = albumSim,
                trackSimilarity = trackSim
            )
        }

        // Gate 3: If query has only track + artist (blank album) and recording/album doesn't verify title
        if (!query.hasAlbum && query.hasTitle && trackSim < 0.48) {
            return ScoredArtworkCandidate(
                candidate = cand.copy(
                    matchTier = ArtworkMatchTier.REJECTED,
                    matchScore = (artistSim * 25.0 + trackSim * 20.0).toInt().coerceIn(0, 38),
                    matchReason = "Track title mismatch",
                    matchedProviders = cand.matchedProviders.ifEmpty { listOf(cand.providerName) },
                    isCompilation = compilationLike
                ),
                raw = raw,
                artistSimilarity = artistSim,
                albumSimilarity = albumSim,
                trackSimilarity = trackSim
            )
        }

        // Weighted score calculation without exceeding 100
        var weighted = 0.0
        when {
            query.hasAlbum && query.hasArtist -> {
                weighted = albumSim * 52.0 + artistSim * 38.0
                if (compilationAlbumMatch && artistSim < 0.35) {
                    // Soundtrack / Various Artists album match when album matches closely
                    weighted = albumSim * 62.0 + if (isExactSoundtrackName(cand.album)) 16.0 else 10.0
                }
                if (query.hasTitle && trackSim >= 0.70) {
                    weighted += trackSim * 10.0
                }
            }
            query.hasAlbum -> {
                // Missing artist: reliable only as POSSIBLE unless track also matches, capped safely
                weighted = albumSim * 68.0 + if (query.hasTitle) trackSim * 14.0 else 0.0
            }
            query.hasTitle && query.hasArtist -> {
                weighted = trackSim * 52.0 + artistSim * 42.0
                if (raw.origin == ArtworkCandidateOrigin.RECORDING_TRACK) weighted += 4.0
            }
            query.hasTitle -> {
                weighted = trackSim * 64.0
            }
            query.hasArtist -> {
                weighted = artistSim * 55.0
            }
        }

        val originBonus = when {
            raw.origin == ArtworkCandidateOrigin.RELEASE && albumSim >= 0.85 -> 3.0
            raw.origin == ArtworkCandidateOrigin.RECORDING_TRACK && trackSim >= 0.85 -> 2.0
            else -> 0.0
        }
        val finalScore = (weighted + originBonus).toInt().coerceIn(0, 100)

        val tier = when {
            // Missing artist or artist-only searches stay POSSIBLE rather than claiming STRONG certainty
            !query.hasArtist && finalScore >= 60 -> ArtworkMatchTier.POSSIBLE
            query.hasAlbum && !query.hasTitle && !query.hasArtist && finalScore >= 55 -> ArtworkMatchTier.POSSIBLE
            query.hasArtist && !query.hasAlbum && !query.hasTitle && finalScore >= 45 -> ArtworkMatchTier.WEAK
            query.hasAlbum && albumSim >= 0.78 && (artistSim >= 0.75 || trackRecordingVerified) && finalScore >= 80 ->
                ArtworkMatchTier.STRONG
            !query.hasAlbum && query.hasTitle && query.hasArtist && trackSim >= 0.84 && artistSim >= 0.84 && finalScore >= 82 ->
                ArtworkMatchTier.STRONG
            compilationAlbumMatch && albumSim >= 0.85 && finalScore >= 68 ->
                if (trackRecordingVerified) ArtworkMatchTier.STRONG else ArtworkMatchTier.POSSIBLE
            finalScore >= 58 -> ArtworkMatchTier.POSSIBLE
            finalScore >= 36 -> ArtworkMatchTier.WEAK
            else -> ArtworkMatchTier.REJECTED
        }

        val reason = buildString {
            val parts = mutableListOf<String>()
            if (query.hasAlbum && albumSim >= 0.75) parts.add("Album match")
            if (query.hasArtist && artistSim >= 0.75) parts.add("Artist match")
            if (query.hasTitle && trackSim >= 0.75) parts.add("Track match")
            if (compilationLike && parts.none { it == "Artist match" }) parts.add("Soundtrack / compilation")
            append(
                parts.ifEmpty { listOf("Partial metadata match") }.joinToString(" · ")
            )
        }

        return ScoredArtworkCandidate(
            candidate = cand.copy(
                matchTier = tier,
                matchScore = finalScore,
                matchReason = reason,
                matchedProviders = cand.matchedProviders.ifEmpty { listOf(cand.providerName) },
                isCompilation = compilationLike
            ),
            raw = raw,
            artistSimilarity = artistSim,
            albumSimilarity = albumSim,
            trackSimilarity = trackSim
        )
    }

    fun evaluateAndRank(
        query: ArtworkQuery,
        rawCandidates: List<RawArtworkCandidate>
    ): ArtworkSearchResult {
        if (!query.isSearchable || rawCandidates.isEmpty()) {
            return ArtworkSearchResult(confidentMatches = emptyList(), weakMatches = emptyList())
        }
        val scored = rawCandidates
            .map { scoreCandidate(query, it) }
            .filter { it.candidate.matchTier != ArtworkMatchTier.REJECTED }

        val merged = deduplicateAndMerge(scored)

        val sorted = merged.sortedWith(
            compareBy<ScoredArtworkCandidate> { tierSortRank(it.candidate.matchTier) }
                .thenByDescending { it.candidate.matchScore }
                .thenByDescending { it.raw.resolutionPx }
                .thenBy { providerPreferenceRank(it.candidate.providerName) }
        )

        val confident = sorted
            .filter {
                it.candidate.matchTier == ArtworkMatchTier.STRONG ||
                    it.candidate.matchTier == ArtworkMatchTier.POSSIBLE
            }
            .map { it.candidate }

        val weak = sorted
            .filter { it.candidate.matchTier == ArtworkMatchTier.WEAK }
            .map { it.candidate }

        return ArtworkSearchResult(
            confidentMatches = confident,
            weakMatches = weak
        )
    }

    internal fun deduplicateAndMerge(scored: List<ScoredArtworkCandidate>): List<ScoredArtworkCandidate> {
        if (scored.isEmpty()) return emptyList()
        val result = mutableListOf<ScoredArtworkCandidate>()
        for (entry in scored) {
            val matchIndex = result.indexOfFirst { existing ->
                areSameArtworkCandidate(existing.candidate, entry.candidate)
            }
            if (matchIndex < 0) {
                result.add(entry)
            } else {
                result[matchIndex] = mergeDuplicateCandidates(result[matchIndex], entry)
            }
        }
        return result
    }

    internal fun areSameArtworkCandidate(a: OnlineArtworkCandidate, b: OnlineArtworkCandidate): Boolean {
        val urlA = canonicalImageKey(a.downloadUrl)
        val urlB = canonicalImageKey(b.downloadUrl)
        if (urlA.isNotBlank() && urlA == urlB) return true

        val mbidA = a.releaseId?.takeIf { it.isNotBlank() && it == b.releaseId }
        if (mbidA != null) return true

        val rgA = a.releaseGroupId?.takeIf { it.isNotBlank() && it == b.releaseGroupId }
        if (rgA != null) return true

        val normAlbumA = normalizeCore(a.album)
        val normAlbumB = normalizeCore(b.album)
        if (normAlbumA.isNotBlank() && normAlbumA == normAlbumB) {
            val normArtistA = normalizeBasic(a.artist)
            val normArtistB = normalizeBasic(b.artist)
            if (normArtistA == normArtistB) return true
            if (artistSimilarity(a.artist, b.artist) >= 0.85) return true
            if ((a.isCompilation || b.isCompilation) &&
                (normArtistA in COMPILATION_ARTIST_MARKERS || normArtistB in COMPILATION_ARTIST_MARKERS)
            ) {
                return true
            }
        }
        return false
    }

    private fun mergeDuplicateCandidates(
        first: ScoredArtworkCandidate,
        second: ScoredArtworkCandidate
    ): ScoredArtworkCandidate {
        val primary = pickPreferredPrimary(first, second)
        val secondary = if (primary === first) second else first

        val mergedProviders = (primary.candidate.matchedProviders + secondary.candidate.matchedProviders +
            listOf(primary.candidate.providerName, secondary.candidate.providerName))
            .flatMap { it.split(" · ") }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val bestScore = max(primary.candidate.matchScore, secondary.candidate.matchScore)
        val bestTier = if (tierSortRank(primary.candidate.matchTier) <= tierSortRank(secondary.candidate.matchTier)) {
            primary.candidate.matchTier
        } else {
            secondary.candidate.matchTier
        }

        val bestPreview = if (primary.raw.resolutionPx >= secondary.raw.resolutionPx) {
            primary.candidate.previewUrl
        } else {
            secondary.candidate.previewUrl
        }
        val bestDownload = if (primary.raw.resolutionPx >= secondary.raw.resolutionPx) {
            primary.candidate.downloadUrl
        } else {
            secondary.candidate.downloadUrl
        }
        val bestResLabel = if (primary.raw.resolutionPx >= secondary.raw.resolutionPx) {
            primary.candidate.resolutionLabel
        } else {
            secondary.candidate.resolutionLabel
        }

        val consolidatedNote = listOf(
            primary.candidate.licenseAndTermsNote,
            secondary.candidate.licenseAndTermsNote
        ).filter { it.isNotBlank() }.distinct().joinToString(" · ")

        val bestReleaseId = primary.candidate.releaseId ?: secondary.candidate.releaseId
        val bestReleaseGroupId = primary.candidate.releaseGroupId ?: secondary.candidate.releaseGroupId

        return primary.copy(
            candidate = primary.candidate.copy(
                previewUrl = bestPreview,
                downloadUrl = bestDownload,
                resolutionLabel = bestResLabel,
                providerName = mergedProviders.joinToString(" · "),
                matchedProviders = mergedProviders,
                licenseAndTermsNote = consolidatedNote,
                matchTier = bestTier,
                matchScore = bestScore,
                releaseId = bestReleaseId,
                releaseGroupId = bestReleaseGroupId,
                isCompilation = primary.candidate.isCompilation || secondary.candidate.isCompilation
            ),
            raw = primary.raw.copy(
                resolutionPx = max(primary.raw.resolutionPx, secondary.raw.resolutionPx)
            )
        )
    }

    private fun pickPreferredPrimary(
        first: ScoredArtworkCandidate,
        second: ScoredArtworkCandidate
    ): ScoredArtworkCandidate {
        val tierCmp = tierSortRank(first.candidate.matchTier).compareTo(tierSortRank(second.candidate.matchTier))
        if (tierCmp != 0) return if (tierCmp < 0) first else second

        val scoreCmp = second.candidate.matchScore.compareTo(first.candidate.matchScore)
        if (scoreCmp != 0) return if (scoreCmp < 0) first else second

        val providerCmp = providerPreferenceRank(first.candidate.providerName)
            .compareTo(providerPreferenceRank(second.candidate.providerName))
        if (providerCmp != 0) return if (providerCmp < 0) first else second

        return if (first.raw.resolutionPx >= second.raw.resolutionPx) first else second
    }

    internal fun canonicalImageKey(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return ""
        return trimmed
            .lowercase(Locale.ROOT)
            .replace("http://", "https://")
            .replace(Regex("/front-(?:250|500|1200)$"), "/front")
            .replace(Regex("/\\d+x\\d+bb\\.(jpg|jpeg|png|webp)$"), "/cover.$1")
            .substringBefore('?')
    }

    private fun tierSortRank(tier: ArtworkMatchTier): Int = when (tier) {
        ArtworkMatchTier.STRONG -> 0
        ArtworkMatchTier.POSSIBLE -> 1
        ArtworkMatchTier.WEAK -> 2
        ArtworkMatchTier.REJECTED -> 3
    }

    private fun providerPreferenceRank(providerName: String): Int = when {
        providerName.contains("MusicBrainz", ignoreCase = true) -> 0
        providerName.contains("iTunes", ignoreCase = true) -> 1
        else -> 2
    }

    private fun levenshteinSimilarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val maxLen = max(a.length, b.length)
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return (1.0 - prev[b.length].toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }
}

/**
 * Lightweight pure-Kotlin JSON parser so repository JSON decoding executes identically
 * in Android production code and plain JVM JUnit4 tests without `org.json` stubs.
 */
internal object ArtworkJsonParser {
    private const val MAX_NESTING_DEPTH = 24

    fun parseObject(rawJson: String): Map<String, Any?>? {
        if (rawJson.isBlank()) return null
        val parsed = runCatching { Reader(rawJson).parseRoot() }.getOrNull() ?: return null
        @Suppress("UNCHECKED_CAST")
        return parsed as? Map<String, Any?>
    }

    private class Reader(private val input: String) {
        private var pos = 0

        fun parseRoot(): Any? {
            skipWhitespace()
            val value = parseValue(0)
            skipWhitespace()
            return value
        }

        private fun parseValue(depth: Int): Any? {
            require(depth <= MAX_NESTING_DEPTH) { "JSON nesting exceeds maximum depth." }
            skipWhitespace()
            require(pos < input.length) { "Unexpected end of JSON input." }
            return when (val c = input[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> parseString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected character '$c' at index $pos")
            }
        }

        private fun parseObject(depth: Int): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWhitespace()
                require(pos < input.length && input[pos] == '"') { "Expected string key at index $pos" }
                val key = parseString()
                skipWhitespace()
                require(pos < input.length && input[pos] == ':') { "Expected ':' at index $pos" }
                pos++
                map[key] = parseValue(depth)
                skipWhitespace()
                if (pos < input.length && input[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < input.length && input[pos] == '}') {
                    pos++
                    return map
                }
                error("Expected ',' or '}' at index $pos")
            }
            error("Unterminated JSON object")
        }

        private fun parseArray(depth: Int): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            }
            while (pos < input.length) {
                list.add(parseValue(depth))
                skipWhitespace()
                if (pos < input.length && input[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < input.length && input[pos] == ']') {
                    pos++
                    return list
                }
                error("Expected ',' or ']' at index $pos")
            }
            error("Unterminated JSON array")
        }

        private fun parseString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (pos < input.length) {
                val c = input[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < input.length) { "Unterminated escape sequence" }
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(pos + 4 <= input.length) { "Incomplete unicode escape" }
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> error("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            var isFloat = false
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            val token = input.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun <T> expectLiteral(literal: String, value: T): T {
            require(input.startsWith(literal, pos)) { "Expected '$literal' at index $pos" }
            pos += literal.length
            return value
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}

internal fun Map<*, *>.jsonObject(key: String): Map<*, *>? = this[key] as? Map<*, *>
internal fun Map<*, *>.jsonArray(key: String): List<*>? = this[key] as? List<*>
internal fun Map<*, *>.jsonString(key: String, default: String = ""): String = (this[key] as? String) ?: default
internal fun Map<*, *>.jsonBoolean(key: String, default: Boolean = false): Boolean = (this[key] as? Boolean) ?: default
internal fun Map<*, *>.jsonLong(key: String, default: Long = 0L): Long = (this[key] as? Number)?.toLong() ?: default

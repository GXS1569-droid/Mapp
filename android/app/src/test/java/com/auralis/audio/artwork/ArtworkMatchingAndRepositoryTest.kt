package com.auralis.audio.artwork

import com.auralis.audio.artwork.ArtworkMatchingEngine.ArtworkCandidateOrigin
import com.auralis.audio.artwork.ArtworkMatchingEngine.ArtworkQuery
import com.auralis.audio.artwork.ArtworkMatchingEngine.RawArtworkCandidate
import com.auralis.audio.domain.model.ArtworkMatchTier
import com.auralis.audio.domain.model.OnlineArtworkCandidate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ArtworkMatchingAndRepositoryTest {

    private fun makeRawCandidate(
        id: String,
        title: String,
        artist: String,
        album: String,
        provider: String = "MusicBrainz & Cover Art Archive",
        origin: ArtworkCandidateOrigin = ArtworkCandidateOrigin.RELEASE,
        matchedTrackTitle: String = "",
        albumArtist: String = "",
        releaseType: String = "",
        isCompilationRelease: Boolean = false,
        releaseId: String? = null,
        releaseGroupId: String? = null,
        resolutionPx: Int = 1200,
        previewUrl: String = "https://example.com/$id-500.jpg",
        downloadUrl: String = "https://example.com/$id-1200.jpg"
    ): RawArtworkCandidate = RawArtworkCandidate(
        candidate = OnlineArtworkCandidate(
            id = id,
            title = title,
            artist = artist,
            album = album,
            previewUrl = previewUrl,
            downloadUrl = downloadUrl,
            resolutionLabel = "${resolutionPx}×${resolutionPx}",
            providerName = provider,
            licenseAndTermsNote = "Test license",
            releaseId = releaseId,
            releaseGroupId = releaseGroupId,
            isCompilation = isCompilationRelease
        ),
        origin = origin,
        matchedTrackTitle = matchedTrackTitle,
        albumArtist = albumArtist,
        releaseType = releaseType,
        isCompilationRelease = isCompilationRelease,
        resolutionPx = resolutionPx
    )

    @Test
    fun ambarsariyaRegression_rejectsDurgaSingleAndPrefersFukreySoundtrack() {
        val query = ArtworkQuery(
            rawTitle = "Ambarsariya",
            rawArtist = "Sona Mohapatra",
            rawAlbum = "Fukrey"
        )
        val durgaRelease = makeRawCandidate(
            id = "itunes_durga",
            title = "Durga The Demon Slayer - Single",
            artist = "Sona Mohapatra",
            album = "Durga The Demon Slayer - Single",
            provider = "Apple iTunes Search API",
            origin = ArtworkCandidateOrigin.RELEASE,
            resolutionPx = 1000
        )
        val durgaSong = makeRawCandidate(
            id = "itunes_durga_song",
            title = "Durga The Demon Slayer",
            artist = "Sona Mohapatra",
            album = "Durga The Demon Slayer - Single",
            provider = "Apple iTunes Search API",
            origin = ArtworkCandidateOrigin.RECORDING_TRACK,
            matchedTrackTitle = "Durga The Demon Slayer",
            resolutionPx = 1000
        )
        val fukreyOst = makeRawCandidate(
            id = "itunes_fukrey",
            title = "Ambarsariya",
            artist = "Sona Mohapatra",
            album = "Fukrey (Original Motion Picture Soundtrack)",
            provider = "Apple iTunes Search API",
            origin = ArtworkCandidateOrigin.RECORDING_TRACK,
            matchedTrackTitle = "Ambarsariya",
            albumArtist = "Ram Sampath",
            isCompilationRelease = true,
            resolutionPx = 1000
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(durgaRelease, durgaSong, fukreyOst))

        assertTrue(result.weakMatches.none { it.album.contains("Durga") })
        assertTrue(result.confidentMatches.none { it.album.contains("Durga") })
        assertEquals(1, result.confidentMatches.size)
        val winner = result.confidentMatches.first()
        assertEquals("Fukrey (Original Motion Picture Soundtrack)", winner.album)
        assertEquals(ArtworkMatchTier.STRONG, winner.matchTier)
    }

    @Test
    fun rightArtistWrongNonBlankAlbum_isRejected() {
        val query = ArtworkQuery(
            rawTitle = "Rolling in the Deep",
            rawArtist = "Adele",
            rawAlbum = "21"
        )
        val wrongAlbum = makeRawCandidate(
            id = "adele_30",
            title = "30",
            artist = "Adele",
            album = "30",
            origin = ArtworkCandidateOrigin.RELEASE
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(wrongAlbum))

        assertTrue(result.confidentMatches.isEmpty())
        assertTrue(result.weakMatches.isEmpty())
    }

    @Test
    fun rightSongTitleWrongArtist_isRejectedOrWeakNeverConfident() {
        val query = ArtworkQuery(
            rawTitle = "Ambarsariya",
            rawArtist = "Sona Mohapatra",
            rawAlbum = "Fukrey"
        )
        val wrongArtistCover = makeRawCandidate(
            id = "cover_track",
            title = "Ambarsariya",
            artist = "Unrelated Cover Band",
            album = "Bollywood Lo-Fi Covers",
            origin = ArtworkCandidateOrigin.RECORDING_TRACK,
            matchedTrackTitle = "Ambarsariya"
        )
        val sameAlbumWrongArtist = makeRawCandidate(
            id = "same_album_wrong_artist",
            title = "Fukrey",
            artist = "Completely Different Artist",
            album = "Fukrey",
            origin = ArtworkCandidateOrigin.RELEASE
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(wrongArtistCover, sameAlbumWrongArtist))

        assertTrue(result.confidentMatches.isEmpty())
        assertTrue(result.weakMatches.all { it.matchTier == ArtworkMatchTier.WEAK })
    }

    @Test
    fun soundtrackAndCompilationAlbum_matchesWithProperTier() {
        val query = ArtworkQuery(
            rawTitle = "Ambarsariya",
            rawArtist = "Sona Mohapatra",
            rawAlbum = "Fukrey"
        )
        val vaSoundtrack = makeRawCandidate(
            id = "caa_rg_fukrey",
            title = "Fukrey (Original Motion Picture Soundtrack)",
            artist = "Various Artists",
            album = "Fukrey (Original Motion Picture Soundtrack)",
            origin = ArtworkCandidateOrigin.RELEASE_GROUP,
            releaseType = "Soundtrack",
            isCompilationRelease = true,
            releaseGroupId = "rg-fukrey-123"
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(vaSoundtrack))

        assertEquals(1, result.confidentMatches.size)
        val match = result.confidentMatches.first()
        assertTrue(match.matchTier == ArtworkMatchTier.POSSIBLE || match.matchTier == ArtworkMatchTier.STRONG)
        assertTrue(match.isCompilation)
    }

    @Test
    fun missingAlbumWithTrackAndArtist_resolvesRecordingToStrongMatch() {
        val query = ArtworkQuery(
            rawTitle = "Ambarsariya",
            rawArtist = "Sona Mohapatra",
            rawAlbum = "Unknown Album"
        )
        assertFalse(query.hasAlbum)

        val recordingCandidate = makeRawCandidate(
            id = "mb_rec_1",
            title = "Ambarsariya",
            artist = "Sona Mohapatra",
            album = "Fukrey (Original Motion Picture Soundtrack)",
            origin = ArtworkCandidateOrigin.RECORDING_TRACK,
            matchedTrackTitle = "Ambarsariya",
            releaseId = "rel-fukrey-1"
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(recordingCandidate))

        assertEquals(1, result.confidentMatches.size)
        assertEquals(ArtworkMatchTier.STRONG, result.confidentMatches.first().matchTier)
        assertEquals("Fukrey (Original Motion Picture Soundtrack)", result.confidentMatches.first().album)
    }

    @Test
    fun missingArtistWithValidAlbum_producesPossibleNeverOverconfidentStrong() {
        val query = ArtworkQuery(
            rawTitle = "",
            rawArtist = "Unknown Artist",
            rawAlbum = "Random Access Memories"
        )
        assertFalse(query.hasArtist)

        val albumCandidate = makeRawCandidate(
            id = "ram_1",
            title = "Random Access Memories",
            artist = "Daft Punk",
            album = "Random Access Memories",
            origin = ArtworkCandidateOrigin.RELEASE,
            releaseId = "rel-ram-1"
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(albumCandidate))

        assertEquals(1, result.confidentMatches.size)
        assertEquals(ArtworkMatchTier.POSSIBLE, result.confidentMatches.first().matchTier)
    }

    @Test
    fun diacriticsPunctuationAndEditionSuffixes_matchCleanly() {
        val query = ArtworkQuery(
            rawTitle = "Drunk in Love",
            rawArtist = "Beyonce",
            rawAlbum = "Beyonce"
        )
        val deluxeCandidate = makeRawCandidate(
            id = "bey_deluxe",
            title = "Drunk in Love",
            artist = "Beyoncé feat. Jay-Z",
            album = "BEYONCÉ (Deluxe Edition) [Explicit]",
            origin = ArtworkCandidateOrigin.RECORDING_TRACK,
            matchedTrackTitle = "Drunk in Love (feat. Jay-Z)"
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(deluxeCandidate))

        assertEquals(1, result.confidentMatches.size)
        assertEquals(ArtworkMatchTier.STRONG, result.confidentMatches.first().matchTier)
    }

    @Test
    fun crossProviderDuplicateConsolidation_mergesWithoutDoubleCreditingScore() {
        val query = ArtworkQuery(
            rawTitle = "Ambarsariya",
            rawArtist = "Sona Mohapatra",
            rawAlbum = "Fukrey"
        )
        val mbCandidate = makeRawCandidate(
            id = "caa_rel_fukrey",
            title = "Ambarsariya",
            artist = "Sona Mohapatra",
            album = "Fukrey (Original Motion Picture Soundtrack)",
            provider = "MusicBrainz & Cover Art Archive",
            origin = ArtworkCandidateOrigin.RECORDING_TRACK,
            matchedTrackTitle = "Ambarsariya",
            releaseId = "rel-fukrey",
            resolutionPx = 1200,
            previewUrl = "https://coverartarchive.org/release/rel-fukrey/front-500",
            downloadUrl = "https://coverartarchive.org/release/rel-fukrey/front-1200"
        )
        val itunesCandidate = makeRawCandidate(
            id = "itunes_fukrey",
            title = "Ambarsariya",
            artist = "Sona Mohapatra",
            album = "Fukrey (Original Motion Picture Soundtrack)",
            provider = "Apple iTunes Search API",
            origin = ArtworkCandidateOrigin.RECORDING_TRACK,
            matchedTrackTitle = "Ambarsariya",
            resolutionPx = 1000,
            previewUrl = "https://is1-ssl.mzstatic.com/image/thumb/x/500x500bb.jpg",
            downloadUrl = "https://is1-ssl.mzstatic.com/image/thumb/x/1000x1000bb.jpg"
        )

        val result = ArtworkMatchingEngine.evaluateAndRank(query, listOf(itunesCandidate, mbCandidate))

        assertEquals(1, result.confidentMatches.size)
        val merged = result.confidentMatches.first()
        assertEquals(2, merged.matchedProviders.size)
        assertTrue(merged.matchedProviders.contains("MusicBrainz & Cover Art Archive"))
        assertTrue(merged.matchedProviders.contains("Apple iTunes Search API"))
        assertTrue(merged.providerName.contains("MusicBrainz"))
        assertTrue(merged.providerName.contains("iTunes"))
        assertTrue(merged.matchScore in 80..100)
        assertEquals("https://coverartarchive.org/release/rel-fukrey/front-1200", merged.downloadUrl)
    }

    @Test
    fun repositorySearchPipeline_queriesMusicBrainzRecordingFallbackAndItunesSongEndpoint() = runBlocking {
        val mbEmptyReleaseJson = """{"releases":[]}"""
        val mbEmptyRgJson = """{"release-groups":[]}"""
        val mbRecordingJson = """
            {
              "recordings": [
                {
                  "id": "rec-1",
                  "title": "Ambarsariya",
                  "artist-credit": [{"name": "Sona Mohapatra"}],
                  "releases": [
                    {
                      "id": "mbid-fukrey-ost",
                      "title": "Fukrey (Original Motion Picture Soundtrack)",
                      "release-group": {
                        "id": "rg-fukrey",
                        "primary-type": "Album",
                        "secondary-types": ["Soundtrack"]
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val itunesResponseJson = """
            {
              "resultCount": 2,
              "results": [
                {
                  "wrapperType": "track",
                  "collectionId": 999111,
                  "collectionName": "Durga The Demon Slayer - Single",
                  "trackName": "Durga The Demon Slayer",
                  "artistName": "Sona Mohapatra",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/durga/100x100bb.jpg"
                },
                {
                  "wrapperType": "track",
                  "collectionId": 664433,
                  "collectionName": "Fukrey (Original Motion Picture Soundtrack)",
                  "trackName": "Ambarsariya",
                  "artistName": "Sona Mohapatra",
                  "collectionArtistName": "Ram Sampath",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/fukrey/100x100bb.jpg"
                }
              ]
            }
        """.trimIndent()

        val requestedUrls = mutableListOf<String>()
        val repo = OnlineArtworkRepository(
            httpGetTextOverride = { url, _ ->
                requestedUrls += url
                when {
                    url.contains("/ws/2/release-group") -> mbEmptyRgJson
                    url.contains("/ws/2/release") -> mbEmptyReleaseJson
                    url.contains("/ws/2/recording") -> mbRecordingJson
                    url.contains("itunes.apple.com/search") -> itunesResponseJson
                    else -> """{}"""
                }
            },
            mbMinIntervalMs = 0L
        )

        val result = repo.searchArtworkRanked(
            title = "Ambarsariya",
            artist = "Sona Mohapatra",
            album = "Fukrey"
        ).getOrThrow()

        assertTrue(requestedUrls.any { it.contains("/ws/2/recording") })
        assertTrue(requestedUrls.any { it.contains("entity=song") })
        assertEquals(1, result.confidentMatches.size)
        val merged = result.confidentMatches.first()
        assertEquals("Fukrey (Original Motion Picture Soundtrack)", merged.album)
        assertEquals(ArtworkMatchTier.STRONG, merged.matchTier)
        assertTrue(result.confidentMatches.none { it.album.contains("Durga") })
    }

    @Test
    fun musicBrainzRateLimitingAndErrorHandling_behaveSafely() = runBlocking {
        var fakeClockMs = 10_000L
        val recordedDelays = mutableListOf<Long>()
        val repo = OnlineArtworkRepository(
            httpGetTextOverride = { url, _ ->
                if (url.contains("musicbrainz.org")) {
                    """{"releases":[],"release-groups":[],"recordings":[]}"""
                } else {
                    throw IOException("Simulated iTunes outage")
                }
            },
            mbMinIntervalMs = 1_100L,
            clockMs = { fakeClockMs },
            sleepFn = { ms ->
                recordedDelays += ms
                fakeClockMs += ms
            }
        )

        // Blank / placeholder query fails cleanly
        val invalidResult = repo.searchArtworkRanked("Unknown Track", "Local File", "Device Storage")
        assertTrue(invalidResult.isFailure)

        // Two sequential MB requests trigger >= 1,100 ms rate-limiting spacing
        repo.fetchMusicBrainzJson("https://musicbrainz.org/ws/2/release?query=test&fmt=json")
        fakeClockMs += 200L
        repo.fetchMusicBrainzJson("https://musicbrainz.org/ws/2/recording?query=test&fmt=json")
        assertEquals(listOf(900L), recordedDelays)

        // Partial outage (iTunes throws while MB returns empty) stays resilient without crashing
        val partialResult = repo.searchArtworkRanked("Ambarsariya", "Sona Mohapatra", "Fukrey")
        assertTrue(partialResult.isSuccess)
        assertTrue(partialResult.getOrThrow().providerErrors.any { it.contains("Apple iTunes") })

        // Lucene special characters are safely escaped
        val escaped = repo.escapeLucene("AC/DC + (Back) [In] \"Black\"?")
        assertTrue(escaped.contains("\\/"))
        assertTrue(escaped.contains("\\+"))
        assertTrue(escaped.contains("\\("))
        assertTrue(escaped.contains("\\)"))
        assertTrue(escaped.contains("\\\""))
        assertTrue(escaped.contains("\\?"))
    }
}

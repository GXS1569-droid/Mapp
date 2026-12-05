package com.auralis.audio.features

import com.auralis.audio.data.local.preferences.FeatureCustomizationCodec
import com.auralis.audio.domain.model.FeatureCustomizationState
import com.auralis.audio.domain.model.FeatureTileAction
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.ui.features.FeatureTileDragMath
import com.auralis.audio.ui.features.FeatureTileRegistry
import com.auralis.audio.ui.features.TileBoundsRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureTileCustomizationTest {

    @Test
    fun `registry contains unique IDs covers all actions and excludes unsupported features`() {
        val ids = FeatureTileRegistry.allFeatures.map { it.id }
        assertEquals("Feature IDs must be unique", ids.size, ids.toSet().size)
        assertEquals(35, FeatureTileRegistry.allFeatures.size)

        // Unsupported features (e.g., Sleep Timer) must not exist in registry
        assertFalse(ids.any { it.contains("sleep", ignoreCase = true) })
        assertFalse(
            FeatureTileRegistry.allFeatures.any {
                it.title.contains("Sleep Timer", ignoreCase = true)
            }
        )

        // Every declared FeatureTileAction must map to at least one real registered tile
        val coveredActions = FeatureTileRegistry.allFeatures.map { it.action }.toSet()
        assertEquals(FeatureTileAction.entries.toSet(), coveredActions)

        // Every destination has default active definitions and valid supported features
        FeatureTileDestination.entries.forEach { dest ->
            val defaults = FeatureTileRegistry.defaultActiveIdsFor(dest)
            assertTrue("Expected defaults for $dest", defaults.isNotEmpty())
            defaults.forEach { id ->
                assertTrue(
                    "Default tile $id must be supported in $dest",
                    FeatureTileRegistry.isSupportedIn(dest, id)
                )
            }
        }
    }

    @Test
    fun `add remove and reorder update active and available lists properly`() {
        var state = FeatureTileRegistry.defaultState()
        val dest = FeatureTileDestination.HOME_SHORTCUTS

        // Music Scanner is supported on Home but inactive by default
        assertFalse("music_scanner" in state.activeIdsFor(dest))
        assertTrue(
            FeatureTileRegistry.availableDefinitionsFor(state, dest)
                .any { it.id == "music_scanner" }
        )

        // Add at index 1
        state = state.addFeature(
            destination = dest,
            featureId = "music_scanner",
            targetIndex = 1,
            validator = FeatureTileRegistry::isSupportedIn
        )
        assertEquals("music_scanner", state.activeIdsFor(dest)[1])
        assertFalse(
            FeatureTileRegistry.availableDefinitionsFor(state, dest)
                .any { it.id == "music_scanner" }
        )

        // Reorder index 1 -> index 4
        val originalBeforeMove = state.activeIdsFor(dest)
        state = state.reorderFeature(dest, fromIndex = 1, toIndex = 4)
        assertEquals("music_scanner", state.activeIdsFor(dest)[4])
        assertEquals(originalBeforeMove.size, state.activeIdsFor(dest).size)
        assertEquals(originalBeforeMove.toSet(), state.activeIdsFor(dest).toSet())

        // Remove returns feature to available
        state = state.removeFeature(
            destination = dest,
            featureId = "music_scanner",
            canRemove = FeatureTileRegistry::isRemovableIn
        )
        assertFalse("music_scanner" in state.activeIdsFor(dest))
        assertTrue(
            FeatureTileRegistry.availableDefinitionsFor(state, dest)
                .any { it.id == "music_scanner" }
        )
    }

    @Test
    fun `non removable constraint applies only in configured destinations`() {
        val state = FeatureTileRegistry.defaultState()

        // Mini-Player keeps Play/Pause non-removable
        assertFalse(FeatureTileRegistry.isRemovableIn(FeatureTileDestination.MINI_PLAYER_CONTROLS, "play_pause"))
        val afterBlockedRemove = state.removeFeature(
            destination = FeatureTileDestination.MINI_PLAYER_CONTROLS,
            featureId = "play_pause",
            canRemove = FeatureTileRegistry::isRemovableIn
        )
        assertTrue("play_pause" in afterBlockedRemove.activeIdsFor(FeatureTileDestination.MINI_PLAYER_CONTROLS))

        // Visualizer shortcuts CAN add and remove Play/Pause freely
        assertTrue(FeatureTileRegistry.isRemovableIn(FeatureTileDestination.VISUALIZATION_SHORTCUTS, "play_pause"))
        val withVisPlay = state.addFeature(
            destination = FeatureTileDestination.VISUALIZATION_SHORTCUTS,
            featureId = "play_pause",
            validator = FeatureTileRegistry::isSupportedIn
        )
        assertTrue("play_pause" in withVisPlay.activeIdsFor(FeatureTileDestination.VISUALIZATION_SHORTCUTS))
        val removedVisPlay = withVisPlay.removeFeature(
            destination = FeatureTileDestination.VISUALIZATION_SHORTCUTS,
            featureId = "play_pause",
            canRemove = FeatureTileRegistry::isRemovableIn
        )
        assertFalse("play_pause" in removedVisPlay.activeIdsFor(FeatureTileDestination.VISUALIZATION_SHORTCUTS))
    }

    @Test
    fun `destinations stay completely independent and restoreDefaultFor scopes cleanly`() {
        var state = FeatureTileRegistry.defaultState()

        val initialNowPlaying = state.activeIdsFor(FeatureTileDestination.NOW_PLAYING_ACTIONS)
        val initialLibrary = state.activeIdsFor(FeatureTileDestination.LIBRARY_QUICK_ACTIONS)

        state = state.addFeature(
            destination = FeatureTileDestination.HOME_SHORTCUTS,
            featureId = "oscilloscope",
            targetIndex = 0,
            validator = FeatureTileRegistry::isSupportedIn
        )
        state = state.addFeature(
            destination = FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS,
            featureId = "crossfeed",
            targetIndex = 0,
            validator = FeatureTileRegistry::isSupportedIn
        )

        assertEquals("oscilloscope", state.activeIdsFor(FeatureTileDestination.HOME_SHORTCUTS).first())
        assertEquals("crossfeed", state.activeIdsFor(FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS).first())
        assertEquals(initialNowPlaying, state.activeIdsFor(FeatureTileDestination.NOW_PLAYING_ACTIONS))
        assertEquals(initialLibrary, state.activeIdsFor(FeatureTileDestination.LIBRARY_QUICK_ACTIONS))

        // Restore only HOME_SHORTCUTS; AUDIO_STUDIO_SHORTCUTS custom tile must remain untouched
        state = FeatureTileRegistry.restoreDefaultFor(state, FeatureTileDestination.HOME_SHORTCUTS)
        assertEquals(
            FeatureTileRegistry.defaultActiveIdsFor(FeatureTileDestination.HOME_SHORTCUTS),
            state.activeIdsFor(FeatureTileDestination.HOME_SHORTCUTS)
        )
        assertEquals("crossfeed", state.activeIdsFor(FeatureTileDestination.AUDIO_STUDIO_SHORTCUTS).first())
    }

    @Test
    fun `unsupported feature cannot be added to incompatible destination`() {
        val state = FeatureTileRegistry.defaultState()
        val updated = state.addFeature(
            destination = FeatureTileDestination.MINI_PLAYER_CONTROLS,
            featureId = "folders",
            validator = FeatureTileRegistry::isSupportedIn
        )
        assertEquals(state, updated)
        assertFalse("folders" in updated.activeIdsFor(FeatureTileDestination.MINI_PLAYER_CONTROLS))
    }

    @Test
    fun `codec round trip preserves custom state filters unknown ids and respects intentional empty lists`() {
        var state = FeatureTileRegistry.defaultState()
        // Empty Home Shortcuts intentionally
        state = state.withDestinationIds(FeatureTileDestination.HOME_SHORTCUTS, emptyList())
        // Reorder Audio Studio and add a new tile
        state = state.addFeature(
            destination = FeatureTileDestination.VISUALIZATION_SHORTCUTS,
            featureId = "shuffle",
            targetIndex = 0,
            validator = FeatureTileRegistry::isSupportedIn
        )

        val encoded = FeatureCustomizationCodec.serialize(state)
        val decoded = FeatureCustomizationCodec.deserialize(encoded)

        assertTrue(decoded.activeIdsFor(FeatureTileDestination.HOME_SHORTCUTS).isEmpty())
        assertEquals("shuffle", decoded.activeIdsFor(FeatureTileDestination.VISUALIZATION_SHORTCUTS).first())
        assertEquals(state.configs, decoded.configs)
    }

    @Test
    fun `codec sanitize strips unknown obsolete ids restores missing essential tiles and handles partial or corrupt json`() {
        val tamperedJson = """
            {
              "schemaVersion": 1,
              "destinations": {
                "home_shortcuts": ["equalizer", "obsolete_sleep_timer", "albums", "equalizer"],
                "mini_player_controls": ["queue", "invalid_id"]
              }
            }
        """.trimIndent()

        val decoded = FeatureCustomizationCodec.deserialize(tamperedJson)
        assertEquals(listOf("equalizer", "albums"), decoded.activeIdsFor(FeatureTileDestination.HOME_SHORTCUTS))

        // Essential play_pause was restored in MINI_PLAYER_CONTROLS even when stripped from JSON
        val miniIds = decoded.activeIdsFor(FeatureTileDestination.MINI_PLAYER_CONTROLS)
        assertEquals(listOf("play_pause", "queue"), miniIds)

        // Omitted destination falls back safely to defaults
        assertEquals(
            FeatureTileRegistry.defaultActiveIdsFor(FeatureTileDestination.LIBRARY_QUICK_ACTIONS),
            decoded.activeIdsFor(FeatureTileDestination.LIBRARY_QUICK_ACTIONS)
        )

        // Corrupt / blank strings fall back cleanly to defaultState()
        assertEquals(FeatureTileRegistry.defaultState(), FeatureCustomizationCodec.deserialize("not-json"))
        assertEquals(FeatureTileRegistry.defaultState(), FeatureCustomizationCodec.deserialize(""))
        assertEquals(FeatureTileRegistry.defaultState(), FeatureCustomizationCodec.deserialize(null))
    }

    @Test
    fun `saved partial config automatically surfaces other supported registry features in available list`() {
        val oldMinimalJson = """
            {
              "schemaVersion": 1,
              "destinations": {
                "home_shortcuts": ["songs", "albums"]
              }
            }
        """.trimIndent()

        val restored = FeatureCustomizationCodec.deserialize(oldMinimalJson)
        val availableHomeIds = FeatureTileRegistry.availableDefinitionsFor(
            restored,
            FeatureTileDestination.HOME_SHORTCUTS
        ).map { it.id }.toSet()

        assertFalse("songs" in availableHomeIds)
        assertFalse("albums" in availableHomeIds)
        assertTrue("equalizer" in availableHomeIds)
        assertTrue("visualization_gallery" in availableHomeIds)
        assertTrue("music_scanner" in availableHomeIds)
    }

    @Test
    fun `drag hit testing resolves active reorder targets and available insertion indices accurately`() {
        val tileBounds = mapOf(
            0 to TileBoundsRect(0f, 100f, 180f, 200f),
            1 to TileBoundsRect(200f, 100f, 380f, 200f),
            2 to TileBoundsRect(0f, 220f, 180f, 320f),
            3 to TileBoundsRect(200f, 220f, 380f, 320f)
        )
        val sectionBounds = TileBoundsRect(0f, 80f, 400f, 360f)

        // Direct hit inside tile 2
        assertEquals(
            2,
            FeatureTileDragMath.findActiveReorderTargetIndex(
                pointerX = 50f,
                pointerY = 260f,
                activeTileBounds = tileBounds,
                itemCount = 4
            )
        )
        // Pointer dragged above top row clamps to 0
        assertEquals(
            0,
            FeatureTileDragMath.findActiveReorderTargetIndex(
                pointerX = 250f,
                pointerY = 40f,
                activeTileBounds = tileBounds,
                itemCount = 4
            )
        )
        // Pointer dragged below bottom row clamps to last index
        assertEquals(
            3,
            FeatureTileDragMath.findActiveReorderTargetIndex(
                pointerX = 50f,
                pointerY = 420f,
                activeTileBounds = tileBounds,
                itemCount = 4
            )
        )

        // Dropping from Available onto left half of tile 1 inserts at index 1
        assertEquals(
            1,
            FeatureTileDragMath.findAvailableInsertTargetIndex(
                pointerX = 220f,
                pointerY = 150f,
                activeTileBounds = tileBounds,
                activeSectionBounds = sectionBounds,
                itemCount = 4
            )
        )
        // Dropping from Available onto right half of tile 1 inserts at index 2
        assertEquals(
            2,
            FeatureTileDragMath.findAvailableInsertTargetIndex(
                pointerX = 350f,
                pointerY = 150f,
                activeTileBounds = tileBounds,
                activeSectionBounds = sectionBounds,
                itemCount = 4
            )
        )
        // Dropping outside Active section returns null (cancels insert)
        assertNull(
            FeatureTileDragMath.findAvailableInsertTargetIndex(
                pointerX = 220f,
                pointerY = 500f,
                activeTileBounds = tileBounds,
                activeSectionBounds = sectionBounds,
                itemCount = 4
            )
        )
        // Dropping into empty Active section inserts at 0
        assertEquals(
            0,
            FeatureTileDragMath.findAvailableInsertTargetIndex(
                pointerX = 120f,
                pointerY = 120f,
                activeTileBounds = emptyMap(),
                activeSectionBounds = sectionBounds,
                itemCount = 0
            )
        )
    }

    @Test
    fun `moveFeatureToIndex handles clamping and missing ids safely`() {
        val state = FeatureCustomizationState(
            configs = mapOf(
                FeatureTileDestination.HOME_SHORTCUTS to listOf("songs", "albums", "artists")
            )
        )
        val moved = state.moveFeatureToIndex(FeatureTileDestination.HOME_SHORTCUTS, "songs", toIndex = 99)
        assertEquals(listOf("albums", "artists", "songs"), moved.activeIdsFor(FeatureTileDestination.HOME_SHORTCUTS))

        val missing = state.moveFeatureToIndex(FeatureTileDestination.HOME_SHORTCUTS, "nonexistent", toIndex = 0)
        assertEquals(state, missing)
    }
}

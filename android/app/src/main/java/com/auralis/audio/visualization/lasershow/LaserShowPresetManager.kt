package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowBuiltInPresets
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Dedicated preset manager for Laser Show.
 * Owns the 6 built-in presets (`Classic Laser`, `Neon Pulse`, `Deep Space`,
 * `Electric Spectrum`, `Sharp Geometry`, `Aurora Glow`) plus user-created custom presets.
 * Built-in presets are immutable/undeletable and completely isolated from EQ/Effects/300-Vis presets.
 */
class LaserShowPresetManager(
    initialCustomPresets: List<LaserShowPreset> = emptyList()
) {
    private val customPresets = mutableListOf<LaserShowPreset>().apply {
        addAll(initialCustomPresets.filter { !it.isBuiltIn })
    }

    private val _presets = MutableStateFlow(buildMergedList())
    val presets: StateFlow<List<LaserShowPreset>> = _presets.asStateFlow()

    fun restoreCustomPresets(restored: List<LaserShowPreset>) {
        customPresets.clear()
        customPresets.addAll(
            restored
                .filter { !it.isBuiltIn && it.name.isNotBlank() }
                .distinctBy { it.id }
                .map { it.copy(settings = it.settings.sanitized(), isBuiltIn = false) }
        )
        _presets.value = buildMergedList()
    }

    fun allPresets(): List<LaserShowPreset> = _presets.value

    fun customPresetsSnapshot(): List<LaserShowPreset> = customPresets.toList()

    fun findPreset(presetId: String?): LaserShowPreset? {
        if (presetId.isNullOrBlank()) return null
        return _presets.value.firstOrNull { it.id == presetId }
    }

    fun saveCustomPreset(
        name: String,
        settings: LaserShowSettings,
        description: String = "Custom Laser Show preset"
    ): LaserShowPreset {
        val cleanName = sanitizePresetName(name)
        val created = LaserShowPreset(
            id = "custom_laser_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            description = description.trim().ifBlank { "Custom Laser Show preset" }.take(120),
            settings = settings.sanitized(),
            isBuiltIn = false
        )
        customPresets.add(created)
        _presets.value = buildMergedList()
        return created
    }

    fun duplicatePreset(presetId: String): LaserShowPreset? {
        val source = findPreset(presetId) ?: return null
        return saveCustomPreset(
            name = "${source.name} Copy",
            settings = source.settings,
            description = source.description
        )
    }

    fun renameCustomPreset(presetId: String, newName: String): LaserShowPreset? {
        val idx = customPresets.indexOfFirst { it.id == presetId }
        if (idx < 0) return null
        val updated = customPresets[idx].copy(name = sanitizePresetName(newName))
        customPresets[idx] = updated
        _presets.value = buildMergedList()
        return updated
    }

    fun updateCustomPresetSettings(presetId: String, settings: LaserShowSettings): LaserShowPreset? {
        val idx = customPresets.indexOfFirst { it.id == presetId }
        if (idx < 0) return null
        val updated = customPresets[idx].copy(settings = settings.sanitized())
        customPresets[idx] = updated
        _presets.value = buildMergedList()
        return updated
    }

    fun deleteCustomPreset(presetId: String): Boolean {
        val removed = customPresets.removeAll { it.id == presetId && !it.isBuiltIn }
        if (removed) {
            _presets.value = buildMergedList()
        }
        return removed
    }

    private fun buildMergedList(): List<LaserShowPreset> =
        LaserShowBuiltInPresets.all + customPresets.toList()

    private fun sanitizePresetName(raw: String): String {
        val trimmed = raw.trim().replace("\n", " ").replace("\t", " ")
        return trimmed.ifBlank { "Custom Laser" }.take(40)
    }
}

package com.auralis.audio.data.repository

import com.auralis.audio.data.local.db.UiProfileDao
import com.auralis.audio.data.local.db.UiProfileEntity
import com.auralis.audio.data.local.db.UiProfileJsonCodec
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.domain.model.UiProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

class UiProfileRepository(
    private val uiProfileDao: UiProfileDao,
    private val settingsRepository: SettingsRepository
) {
    private val _activeProfileId = MutableStateFlow(UiDesignSystemDefaults.ID_MODERN_GLASS)
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    private val _activeConfig = MutableStateFlow(
        UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)
    )
    val activeConfig: StateFlow<UiConfig> = _activeConfig.asStateFlow()

    val profiles: Flow<List<UiProfile>> = uiProfileDao.observeAll().map { entities ->
        if (entities.isEmpty()) {
            UiDesignSystemDefaults.builtInProfiles()
        } else {
            entities.map(::entityToDomain)
        }
    }

    suspend fun ensureSeededAndRestoreActive() {
        val existing = uiProfileDao.getAll()
        val existingIds = existing.map { it.id }.toSet()
        val seeds = UiDesignSystemDefaults.builtInProfiles()
        val missingSeeds = seeds.filter { it.id !in existingIds }.map(::domainToEntity)
        if (missingSeeds.isNotEmpty()) {
            uiProfileDao.upsertAll(missingSeeds)
        }

        val savedId = settingsRepository.loadActiveUiProfileId()
        val savedConfigJson = settingsRepository.loadActiveUiConfigJson()
        val restoredById = savedId?.let { uiProfileDao.getById(it) }?.let(::entityToDomain)

        val chosenProfile = restoredById ?: seeds.first()
        // Built-in profiles are factory presets, not user-editable profiles. Refresh the
        // built-in Modern Glass preset so existing installations receive the redesigned UI.
        // Custom profiles continue restoring their saved configuration unchanged.
        val restoredConfig = if (
            chosenProfile.isBuiltIn &&
            chosenProfile.id == UiDesignSystemDefaults.ID_MODERN_GLASS
        ) {
            UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)
        } else if (savedConfigJson != null) {
            UiProfileJsonCodec.deserializeConfigJson(savedConfigJson) ?: chosenProfile.config
        } else {
            chosenProfile.config
        }.sanitized()

        _activeProfileId.value = chosenProfile.id
        _activeConfig.value = restoredConfig
    }

    suspend fun selectProfile(profileId: String): UiProfile? {
        val entity = uiProfileDao.getById(profileId)
        val profile = if (entity != null) {
            entityToDomain(entity)
        } else {
            UiDesignSystemDefaults.builtInProfiles().firstOrNull { it.id == profileId }
        } ?: return null

        val sanitized = profile.config.sanitized()
        _activeProfileId.value = profile.id
        _activeConfig.value = sanitized
        settingsRepository.saveActiveUiProfile(
            profileId = profile.id,
            configJson = UiProfileJsonCodec.serializeConfigJson(sanitized)
        )
        return profile.copy(config = sanitized)
    }

    suspend fun selectDesignSystem(system: UiDesignSystem): UiProfile {
        val targetId = UiDesignSystemDefaults.profileIdFor(system)
        return selectProfile(targetId) ?: run {
            val fallback = UiProfile(
                id = targetId,
                name = system.displayName,
                isBuiltIn = true,
                updatedAtEpochMs = System.currentTimeMillis(),
                config = UiDesignSystemDefaults.presetFor(system)
            )
            _activeProfileId.value = fallback.id
            _activeConfig.value = fallback.config
            settingsRepository.saveActiveUiProfile(
                profileId = fallback.id,
                configJson = UiProfileJsonCodec.serializeConfigJson(fallback.config)
            )
            fallback
        }
    }

    /**
     * Applies [config] to the active profile. If the currently active profile is one of the 4
     * immutable built-in design systems, a customizable profile ("<System> · Custom") is created or
     * updated automatically so built-in factory presets remain clean and restorable.
     */
    suspend fun applyCustomConfig(config: UiConfig): UiProfile {
        val sanitized = config.sanitized()
        val currentId = _activeProfileId.value
        val current = uiProfileDao.getById(currentId)?.let(::entityToDomain)

        val targetProfile = if (current != null && !current.isBuiltIn) {
            current.copy(
                updatedAtEpochMs = System.currentTimeMillis(),
                config = sanitized
            )
        } else {
            val baseName = "${sanitized.designSystem.displayName} (Custom)"
            val existingCustom = uiProfileDao.getAll()
                .firstOrNull { !it.isBuiltIn && it.name.equals(baseName, ignoreCase = true) }
            if (existingCustom != null) {
                entityToDomain(existingCustom).copy(
                    updatedAtEpochMs = System.currentTimeMillis(),
                    config = sanitized
                )
            } else {
                UiProfile(
                    id = "ui_${UUID.randomUUID()}",
                    name = baseName,
                    isBuiltIn = false,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    config = sanitized
                )
            }
        }

        uiProfileDao.upsert(domainToEntity(targetProfile))
        _activeProfileId.value = targetProfile.id
        _activeConfig.value = sanitized
        settingsRepository.saveActiveUiProfile(
            profileId = targetProfile.id,
            configJson = UiProfileJsonCodec.serializeConfigJson(sanitized)
        )
        return targetProfile
    }

    suspend fun createProfile(name: String, baseConfig: UiConfig): UiProfile {
        val trimmed = name.trim().ifEmpty { "Custom Studio Profile" }.take(60)
        val sanitized = baseConfig.sanitized()
        val created = UiProfile(
            id = "ui_${UUID.randomUUID()}",
            name = trimmed,
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            config = sanitized
        )
        uiProfileDao.upsert(domainToEntity(created))
        _activeProfileId.value = created.id
        _activeConfig.value = sanitized
        settingsRepository.saveActiveUiProfile(
            profileId = created.id,
            configJson = UiProfileJsonCodec.serializeConfigJson(sanitized)
        )
        return created
    }

    suspend fun duplicateProfile(sourceId: String): UiProfile? {
        val source = getProfileById(sourceId) ?: return null
        val baseName = "${source.name} Copy".take(60)
        return createProfile(baseName, source.config)
    }

    suspend fun renameProfile(profileId: String, newName: String): UiProfile? {
        val trimmed = newName.trim().take(60)
        if (trimmed.isEmpty()) return null
        val existing = uiProfileDao.getById(profileId) ?: return null
        if (existing.isBuiltIn) return null
        val updated = existing.copy(
            name = trimmed,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        uiProfileDao.upsert(updated)
        return entityToDomain(updated)
    }

    suspend fun deleteProfile(profileId: String): Boolean {
        val existing = uiProfileDao.getById(profileId) ?: return false
        if (existing.isBuiltIn) return false
        uiProfileDao.deleteCustomById(profileId)
        if (_activeProfileId.value == profileId) {
            val parsedSystem = UiProfileJsonCodec.deserializeConfigJson(existing.configJson)?.designSystem
                ?: UiDesignSystem.MODERN_GLASS
            selectDesignSystem(parsedSystem)
        }
        return true
    }

    suspend fun restoreDefaultsForSystem(system: UiDesignSystem): UiProfile =
        selectDesignSystem(system)

    suspend fun exportProfileJson(profileId: String): String? {
        val profile = getProfileById(profileId) ?: return null
        return UiProfileJsonCodec.exportProfileJson(profile)
    }

    suspend fun importProfileJson(rawJson: String, applyImmediately: Boolean = true): Result<UiProfile> {
        val assignedId = "ui_${UUID.randomUUID()}"
        val parsed = UiProfileJsonCodec.parseProfileJson(rawJson, assignedId)
        return parsed.map { imported ->
            val existingNames = uiProfileDao.getAll().map { it.name.lowercase() }.toSet()
            val uniqueName = if (imported.name.lowercase() in existingNames) {
                "${imported.name} (Imported)".take(60)
            } else {
                imported.name
            }
            val finalProfile = imported.copy(name = uniqueName)
            uiProfileDao.upsert(domainToEntity(finalProfile))
            if (applyImmediately) {
                _activeProfileId.value = finalProfile.id
                _activeConfig.value = finalProfile.config
                settingsRepository.saveActiveUiProfile(
                    profileId = finalProfile.id,
                    configJson = UiProfileJsonCodec.serializeConfigJson(finalProfile.config)
                )
            }
            finalProfile
        }
    }

    private suspend fun getProfileById(id: String): UiProfile? {
        uiProfileDao.getById(id)?.let { return entityToDomain(it) }
        return UiDesignSystemDefaults.builtInProfiles().firstOrNull { it.id == id }
    }

    private fun entityToDomain(entity: UiProfileEntity): UiProfile {
        val config = UiProfileJsonCodec.deserializeConfigJson(entity.configJson)
            ?: UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)
        return UiProfile(
            id = entity.id,
            name = entity.name,
            isBuiltIn = entity.isBuiltIn,
            updatedAtEpochMs = entity.updatedAtEpochMs,
            config = config.sanitized()
        )
    }

    private fun domainToEntity(profile: UiProfile): UiProfileEntity = UiProfileEntity(
        id = profile.id,
        name = profile.name,
        isBuiltIn = profile.isBuiltIn,
        updatedAtEpochMs = profile.updatedAtEpochMs,
        configJson = UiProfileJsonCodec.serializeConfigJson(profile.config.sanitized())
    )
}

package com.auralis.audio.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.auralis.audio.domain.model.MilkDropCompatibilityStatus
import com.auralis.audio.domain.model.MilkDropPresetInfo

@Entity(tableName = "milkdrop_presets")
data class MilkDropPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val author: String,
    val collectionName: String,
    val relativePath: String,
    val sourceUri: String?,
    val localCopyPath: String?,
    val isBuiltIn: Boolean,
    val isFavorite: Boolean,
    val compatibility: String,
    val compatibilityNote: String,
    val importedAtEpochMs: Long
) {
    fun toDomain(): MilkDropPresetInfo = MilkDropPresetInfo(
        id = id,
        name = name,
        author = author,
        collectionName = collectionName,
        relativePath = relativePath,
        sourceUri = sourceUri,
        localCopyPath = localCopyPath,
        isBuiltIn = isBuiltIn,
        isFavorite = isFavorite,
        compatibility = runCatching { MilkDropCompatibilityStatus.valueOf(compatibility) }
            .getOrDefault(MilkDropCompatibilityStatus.FULL_MILKDROP_CORE),
        compatibilityNote = compatibilityNote,
        importedAtEpochMs = importedAtEpochMs
    )

    companion object {
        fun fromDomain(info: MilkDropPresetInfo): MilkDropPresetEntity = MilkDropPresetEntity(
            id = info.id,
            name = info.name,
            author = info.author,
            collectionName = info.collectionName,
            relativePath = info.relativePath,
            sourceUri = info.sourceUri,
            localCopyPath = info.localCopyPath,
            isBuiltIn = info.isBuiltIn,
            isFavorite = info.isFavorite,
            compatibility = info.compatibility.name,
            compatibilityNote = info.compatibilityNote,
            importedAtEpochMs = info.importedAtEpochMs
        )
    }
}

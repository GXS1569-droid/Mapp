package com.auralis.audio.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ui_profiles")
data class UiProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val updatedAtEpochMs: Long,
    val configJson: String
)

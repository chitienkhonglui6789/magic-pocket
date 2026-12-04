package com.magicpocket.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "day_mark")
data class DayMarkEntity(
    @PrimaryKey
    val dateEpochDay: Long,
    val kind: String,
    val createdAt: Long,
)

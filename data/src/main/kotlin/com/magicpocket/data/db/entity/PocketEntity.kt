package com.magicpocket.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pocket")
data class PocketEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val kind: String,
    @ColumnInfo(defaultValue = "0")
    val initialBalance: Long = 0L,
    val sortOrder: Int,
    @ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false,
    val createdAt: Long,
)

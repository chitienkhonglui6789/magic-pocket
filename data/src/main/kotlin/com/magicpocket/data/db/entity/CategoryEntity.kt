package com.magicpocket.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val iconKey: String,
    val colorIndex: Int,
    val kind: String,
    val sortOrder: Int,
    @ColumnInfo(defaultValue = "0")
    val isHidden: Boolean = false,
    val createdAt: Long,
)

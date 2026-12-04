package com.magicpocket.domain.model

enum class CategoryKind {
    EXPENSE,
    INCOME,
}

data class Category(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorIndex: Int,
    val kind: CategoryKind,
    val sortOrder: Int,
    val isHidden: Boolean,
    val createdAtMillis: Long,
)

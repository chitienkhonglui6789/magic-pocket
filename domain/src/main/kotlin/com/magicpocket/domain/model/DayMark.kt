package com.magicpocket.domain.model

enum class DayMarkKind {
    NO_SPEND,
}

data class DayMark(
    val dateEpochDay: Long,
    val kind: DayMarkKind,
    val createdAtMillis: Long,
)

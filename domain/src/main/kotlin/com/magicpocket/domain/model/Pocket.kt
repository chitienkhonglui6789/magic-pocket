package com.magicpocket.domain.model

enum class PocketKind {
    CASH,
    BANK,
    EWALLET,
    CARD,
    OTHER,
}

data class Pocket(
    val id: Long,
    val name: String,
    val kind: PocketKind,
    val initialBalance: Money,
    val sortOrder: Int,
    val isArchived: Boolean,
    val createdAtMillis: Long,
)

data class PocketWithBalance(
    val pocket: Pocket,
    val balance: Money,
)

data class PocketMonthlySummary(
    val pocketId: Long,
    val incomeTotal: Money,
    val expenseTotal: Money,
)

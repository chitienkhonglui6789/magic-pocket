package com.magicpocket.domain.model

data class Pocket(
    val id: Long,
    val name: String,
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

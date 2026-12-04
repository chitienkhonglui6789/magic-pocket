package com.magicpocket.domain.model

enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER,
    ADJUSTMENT,
}

data class Transaction(
    val id: Long,
    val type: TransactionType,
    val amount: Money,
    val categoryId: Long?,
    val pocketId: Long,
    val toPocketId: Long?,
    val note: String?,
    val occurredAtMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

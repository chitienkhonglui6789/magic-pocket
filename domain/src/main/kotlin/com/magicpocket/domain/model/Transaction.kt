package com.magicpocket.domain.model

enum class TransactionType {
    EXPENSE,
    INCOME,
    ADJUSTMENT,
}

data class Transaction(
    val id: Long,
    val type: TransactionType,
    val amount: Money,
    val pocketId: Long,
    val note: String?,
    val occurredAtMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

data class TransactionFilter(
    val query: String = "",
    val pocketId: Long? = null,
    val type: TransactionType? = null,
    val startMillis: Long? = null,
    val endMillis: Long? = null,
)

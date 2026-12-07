package com.magicpocket.data.mapper

import com.magicpocket.data.db.dao.PocketWithBalanceRow
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType

fun PocketEntity.toDomain(): Pocket =
    Pocket(
        id = id,
        name = name,
        kind = enumValueOrDefault(kind, PocketKind.OTHER),
        initialBalance = Money(initialBalance),
        sortOrder = sortOrder,
        isArchived = isArchived,
        createdAtMillis = createdAt,
    )

fun Pocket.toEntity(): PocketEntity =
    PocketEntity(
        id = id,
        name = name,
        kind = kind.name,
        initialBalance = initialBalance.amountVnd,
        sortOrder = sortOrder,
        isArchived = isArchived,
        createdAt = createdAtMillis,
    )

fun PocketWithBalanceRow.toDomain(): PocketWithBalance =
    PocketWithBalance(
        pocket = pocket.toDomain(),
        balance = Money(balance),
    )

fun TransactionEntity.toDomain(): Transaction =
    Transaction(
        id = id,
        type = enumValueOrDefault(type, TransactionType.EXPENSE),
        amount = Money(amount),
        pocketId = pocketId,
        note = note,
        occurredAtMillis = occurredAt,
        createdAtMillis = createdAt,
        updatedAtMillis = updatedAt,
    )

fun Transaction.toEntity(preserveId: Boolean = true): TransactionEntity =
    TransactionEntity(
        id = if (preserveId) id else 0L,
        type = type.name,
        amount = amount.amountVnd,
        pocketId = pocketId,
        note = note,
        occurredAt = occurredAtMillis,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis,
    )

private inline fun <reified T : Enum<T>> enumValueOrDefault(
    raw: String,
    default: T,
): T = enumValues<T>().firstOrNull { it.name == raw } ?: default

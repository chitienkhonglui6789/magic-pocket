package com.magicpocket.data.mapper

import com.magicpocket.data.db.dao.PocketWithBalanceRow
import com.magicpocket.data.db.entity.CategoryEntity
import com.magicpocket.data.db.entity.DayMarkEntity
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.DayMark
import com.magicpocket.domain.model.DayMarkKind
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

fun CategoryEntity.toDomain(): Category =
    Category(
        id = id,
        name = name,
        iconKey = iconKey,
        colorIndex = colorIndex,
        kind = enumValueOrDefault(kind, CategoryKind.EXPENSE),
        sortOrder = sortOrder,
        isHidden = isHidden,
        createdAtMillis = createdAt,
    )

fun Category.toEntity(): CategoryEntity =
    CategoryEntity(
        id = id,
        name = name,
        iconKey = iconKey,
        colorIndex = colorIndex,
        kind = kind.name,
        sortOrder = sortOrder,
        isHidden = isHidden,
        createdAt = createdAtMillis,
    )

fun TransactionEntity.toDomain(): Transaction =
    Transaction(
        id = id,
        type = enumValueOrDefault(type, TransactionType.EXPENSE),
        amount = Money(amount),
        categoryId = categoryId,
        pocketId = pocketId,
        toPocketId = toPocketId,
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
        categoryId = categoryId,
        pocketId = pocketId,
        toPocketId = toPocketId,
        note = note,
        occurredAt = occurredAtMillis,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis,
    )

fun DayMarkEntity.toDomain(): DayMark =
    DayMark(
        dateEpochDay = dateEpochDay,
        kind = enumValueOrDefault(kind, DayMarkKind.NO_SPEND),
        createdAtMillis = createdAt,
    )

fun DayMark.toEntity(): DayMarkEntity =
    DayMarkEntity(
        dateEpochDay = dateEpochDay,
        kind = kind.name,
        createdAt = createdAtMillis,
    )

private inline fun <reified T : Enum<T>> enumValueOrDefault(
    raw: String,
    default: T,
): T = enumValues<T>().firstOrNull { it.name == raw } ?: default

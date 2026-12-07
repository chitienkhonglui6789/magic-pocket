package com.magicpocket.domain.testutil

import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType

object DomainTestFixtures {
    val cashPocket =
        Pocket(
            id = 1L,
            name = "Tiền mặt",
            kind = PocketKind.CASH,
            initialBalance = Money(1_000_000L),
            sortOrder = 0,
            isArchived = false,
            createdAtMillis = 1_000L,
        )

    val bankPocket =
        Pocket(
            id = 2L,
            name = "Ngân hàng",
            kind = PocketKind.BANK,
            initialBalance = Money(5_000_000L),
            sortOrder = 1,
            isArchived = false,
            createdAtMillis = 1_000L,
        )

    val archivedPocket =
        Pocket(
            id = 3L,
            name = "Ví cũ",
            kind = PocketKind.EWALLET,
            initialBalance = Money(200_000L),
            sortOrder = 2,
            isArchived = true,
            createdAtMillis = 1_000L,
        )

    fun txn(
        id: Long = 0L,
        type: TransactionType = TransactionType.EXPENSE,
        amountVnd: Long = 25_000L,
        pocketId: Long = 1L,
        note: String? = null,
        occurredAtMillis: Long = TestClock.DEFAULT_START_MILLIS,
    ): Transaction =
        Transaction(
            id = id,
            type = type,
            amount = Money(amountVnd),
            pocketId = pocketId,
            note = note,
            occurredAtMillis = occurredAtMillis,
            createdAtMillis = occurredAtMillis,
            updatedAtMillis = occurredAtMillis,
        )
}

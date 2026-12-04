package com.magicpocket.domain.testutil

import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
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

    val foodCategory =
        Category(
            id = 1L,
            name = "Ăn uống",
            iconKey = "restaurant",
            colorIndex = 0,
            kind = CategoryKind.EXPENSE,
            sortOrder = 0,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val coffeeCategory =
        Category(
            id = 2L,
            name = "Cà phê",
            iconKey = "coffee",
            colorIndex = 1,
            kind = CategoryKind.EXPENSE,
            sortOrder = 1,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val transportCategory =
        Category(
            id = 3L,
            name = "Đi lại",
            iconKey = "commute",
            colorIndex = 2,
            kind = CategoryKind.EXPENSE,
            sortOrder = 2,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val shoppingCategory =
        Category(
            id = 4L,
            name = "Mua sắm",
            iconKey = "shopping",
            colorIndex = 3,
            kind = CategoryKind.EXPENSE,
            sortOrder = 3,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val billCategory =
        Category(
            id = 5L,
            name = "Hóa đơn",
            iconKey = "receipt",
            colorIndex = 4,
            kind = CategoryKind.EXPENSE,
            sortOrder = 4,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val entertainmentCategory =
        Category(
            id = 6L,
            name = "Giải trí",
            iconKey = "movie",
            colorIndex = 5,
            kind = CategoryKind.EXPENSE,
            sortOrder = 5,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val healthCategory =
        Category(
            id = 7L,
            name = "Sức khỏe",
            iconKey = "health",
            colorIndex = 6,
            kind = CategoryKind.EXPENSE,
            sortOrder = 6,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val hiddenExpenseCategory =
        Category(
            id = 8L,
            name = "Danh mục ẩn",
            iconKey = "more",
            colorIndex = 7,
            kind = CategoryKind.EXPENSE,
            sortOrder = 7,
            isHidden = true,
            createdAtMillis = 1_000L,
        )

    val salaryCategory =
        Category(
            id = 11L,
            name = "Lương",
            iconKey = "payments",
            colorIndex = 0,
            kind = CategoryKind.INCOME,
            sortOrder = 0,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val bonusCategory =
        Category(
            id = 12L,
            name = "Thưởng",
            iconKey = "card_giftcard",
            colorIndex = 1,
            kind = CategoryKind.INCOME,
            sortOrder = 1,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val defaultExpenseCategories =
        listOf(
            foodCategory,
            coffeeCategory,
            transportCategory,
            shoppingCategory,
            billCategory,
            entertainmentCategory,
            healthCategory,
        )

    val defaultCategories =
        defaultExpenseCategories + listOf(hiddenExpenseCategory, salaryCategory, bonusCategory)

    fun txn(
        id: Long = 0L,
        type: TransactionType = TransactionType.EXPENSE,
        amountVnd: Long = 25_000L,
        categoryId: Long? = 1L,
        pocketId: Long = 1L,
        toPocketId: Long? = null,
        note: String? = null,
        occurredAtMillis: Long = TestClock.DEFAULT_START_MILLIS,
    ): Transaction =
        Transaction(
            id = id,
            type = type,
            amount = Money(amountVnd),
            categoryId = categoryId,
            pocketId = pocketId,
            toPocketId = toPocketId,
            note = note,
            occurredAtMillis = occurredAtMillis,
            createdAtMillis = occurredAtMillis,
            updatedAtMillis = occurredAtMillis,
        )
}

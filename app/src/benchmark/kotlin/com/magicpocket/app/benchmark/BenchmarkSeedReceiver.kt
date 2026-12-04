package com.magicpocket.app.benchmark

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.data.db.DatabaseCallback
import com.magicpocket.data.db.entity.CategoryEntity
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.DayMarkKind
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class BenchmarkSeedReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val app = context.applicationContext as MagicPocketApplication
        val container = app.container
        val database = container.database
        val clock = container.clock

        runBlocking(Dispatchers.IO) {
            val nowMillis = clock.nowMillis()
            val db = database.openHelper.writableDatabase

            val (pocketIds, expenseCategoryIds, incomeCategoryIds) =
                ensureBaseReferenceData(
                    database = database,
                    nowMillis = nowMillis,
                )

            val primaryPocketId = pocketIds.first()
            val secondaryPocketId = pocketIds.getOrElse(1) { primaryPocketId }
            val zoneId = clock.zoneId()
            val today = TimeBounds.todayDate(clock)
            val todayEpochDay = today.toEpochDay()

            database.runInTransaction {
                db.execSQL("DELETE FROM txn")
                db.execSQL("DELETE FROM day_mark")

                val insertTxnStmt =
                    db.compileStatement(
                        "INSERT INTO txn " +
                            "(type, amount, categoryId, pocketId, toPocketId, " +
                            "note, occurredAt, createdAt, updatedAt) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    )

                try {
                    for (i in 0 until TOTAL_TRANSACTIONS) {
                        val rawOffset = (i * 179L) / TOTAL_TRANSACTIONS
                        val dayOffset = if (rawOffset in NO_SPEND_DAY_OFFSETS) rawOffset + 1L else rawOffset
                        val dayDate = today.minusDays(dayOffset)
                        val dayStartMillis = dayDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
                        val minuteOffset = ((i * 37) % 720) + 420
                        val occurredAt = minOf(dayStartMillis + minuteOffset * 60_000L, nowMillis)

                        val bucket = i % 100
                        val type: TransactionType
                        val amount: Long
                        val categoryId: Long?
                        val pocketId: Long
                        val toPocketId: Long?
                        val note: String?

                        when {
                            bucket < 78 -> {
                                type = TransactionType.EXPENSE
                                amount = ((i % 45) + 1) * 5_000L + 10_000L
                                categoryId =
                                    if (i % 12 == 0) {
                                        null
                                    } else {
                                        expenseCategoryIds[i % expenseCategoryIds.size]
                                    }
                                pocketId = if (i % 4 == 0) secondaryPocketId else primaryPocketId
                                toPocketId = null
                                note =
                                    if (i % 5 == 0) {
                                        null
                                    } else {
                                        EXPENSE_NOTES[i % EXPENSE_NOTES.size]
                                    }
                            }

                            bucket < 92 -> {
                                type = TransactionType.INCOME
                                amount = ((i % 20) + 1) * 150_000L
                                categoryId =
                                    if (i % 20 == 0) {
                                        null
                                    } else {
                                        incomeCategoryIds[i % incomeCategoryIds.size]
                                    }
                                pocketId = primaryPocketId
                                toPocketId = null
                                note =
                                    if (i % 4 == 0) {
                                        null
                                    } else {
                                        INCOME_NOTES[i % INCOME_NOTES.size]
                                    }
                            }

                            bucket < 98 && secondaryPocketId != primaryPocketId -> {
                                type = TransactionType.TRANSFER
                                amount = ((i % 10) + 1) * 100_000L
                                categoryId = null
                                pocketId = primaryPocketId
                                toPocketId = secondaryPocketId
                                note = TRANSFER_NOTES[i % TRANSFER_NOTES.size]
                            }

                            else -> {
                                type = TransactionType.ADJUSTMENT
                                amount = if (i % 2 == 0) 25_000L else -15_000L
                                categoryId = null
                                pocketId = primaryPocketId
                                toPocketId = null
                                note = "Điều chỉnh đối chiếu số dư"
                            }
                        }

                        insertTxnStmt.bindString(1, type.name)
                        insertTxnStmt.bindLong(2, amount)
                        if (categoryId != null) {
                            insertTxnStmt.bindLong(3, categoryId)
                        } else {
                            insertTxnStmt.bindNull(3)
                        }
                        insertTxnStmt.bindLong(4, pocketId)
                        if (toPocketId != null) {
                            insertTxnStmt.bindLong(5, toPocketId)
                        } else {
                            insertTxnStmt.bindNull(5)
                        }
                        if (note != null) {
                            insertTxnStmt.bindString(6, note)
                        } else {
                            insertTxnStmt.bindNull(6)
                        }
                        insertTxnStmt.bindLong(7, occurredAt)
                        insertTxnStmt.bindLong(8, occurredAt)
                        insertTxnStmt.bindLong(9, occurredAt)
                        insertTxnStmt.executeInsert()
                        insertTxnStmt.clearBindings()
                    }
                } finally {
                    insertTxnStmt.close()
                }

                val insertDayMarkStmt =
                    db.compileStatement(
                        "INSERT OR REPLACE INTO day_mark (dateEpochDay, kind, createdAt) VALUES (?, ?, ?)",
                    )
                try {
                    for (offset in NO_SPEND_DAY_OFFSETS) {
                        insertDayMarkStmt.bindLong(1, todayEpochDay - offset)
                        insertDayMarkStmt.bindString(2, DayMarkKind.NO_SPEND.name)
                        insertDayMarkStmt.bindLong(3, nowMillis)
                        insertDayMarkStmt.executeInsert()
                        insertDayMarkStmt.clearBindings()
                    }
                } finally {
                    insertDayMarkStmt.close()
                }
            }

            database.invalidationTracker.refreshVersionsAsync()
        }

        resultCode = Activity.RESULT_OK
        resultData = "SEEDED:$TOTAL_TRANSACTIONS"
    }

    private suspend fun ensureBaseReferenceData(
        database: com.magicpocket.data.db.MagicPocketDatabase,
        nowMillis: Long,
    ): ReferenceData {
        val pocketDao = database.pocketDao()
        val categoryDao = database.categoryDao()

        val activePockets = pocketDao.getAllOnce().filter { !it.isArchived }.toMutableList()
        if (activePockets.isEmpty()) {
            val cashId =
                pocketDao.insert(
                    PocketEntity(
                        name = DatabaseCallback.DEFAULT_POCKET_NAME,
                        kind = PocketKind.CASH.name,
                        initialBalance = 0L,
                        sortOrder = 0,
                        isArchived = false,
                        createdAt = nowMillis,
                    ),
                )
            pocketDao.getById(cashId)?.let { activePockets.add(it) }
        }
        if (activePockets.size < 2) {
            val bankId =
                pocketDao.insert(
                    PocketEntity(
                        name = "Ngân hàng",
                        kind = PocketKind.BANK.name,
                        initialBalance = 5_000_000L,
                        sortOrder = activePockets.size,
                        isArchived = false,
                        createdAt = nowMillis,
                    ),
                )
            pocketDao.getById(bankId)?.let { activePockets.add(it) }
        }

        var categories = categoryDao.getAllOnce()
        var expenseIds = categories.filter { !it.isHidden && it.kind == CategoryKind.EXPENSE.name }.map { it.id }
        if (expenseIds.isEmpty()) {
            DEFAULT_EXPENSE_SEEDS.forEachIndexed { index, (name, icon) ->
                categoryDao.insert(
                    CategoryEntity(
                        name = name,
                        iconKey = icon,
                        colorIndex = index,
                        kind = CategoryKind.EXPENSE.name,
                        sortOrder = index,
                        isHidden = false,
                        createdAt = nowMillis,
                    ),
                )
            }
            categories = categoryDao.getAllOnce()
            expenseIds = categories.filter { !it.isHidden && it.kind == CategoryKind.EXPENSE.name }.map { it.id }
        }

        var incomeIds = categories.filter { !it.isHidden && it.kind == CategoryKind.INCOME.name }.map { it.id }
        if (incomeIds.isEmpty()) {
            DEFAULT_INCOME_SEEDS.forEachIndexed { index, (name, icon) ->
                categoryDao.insert(
                    CategoryEntity(
                        name = name,
                        iconKey = icon,
                        colorIndex = index,
                        kind = CategoryKind.INCOME.name,
                        sortOrder = index,
                        isHidden = false,
                        createdAt = nowMillis,
                    ),
                )
            }
            categories = categoryDao.getAllOnce()
            incomeIds = categories.filter { !it.isHidden && it.kind == CategoryKind.INCOME.name }.map { it.id }
        }

        return ReferenceData(
            pocketIds = activePockets.map { it.id },
            expenseCategoryIds = expenseIds,
            incomeCategoryIds = incomeIds,
        )
    }

    private data class ReferenceData(
        val pocketIds: List<Long>,
        val expenseCategoryIds: List<Long>,
        val incomeCategoryIds: List<Long>,
    )

    companion object {
        const val TOTAL_TRANSACTIONS = 5_020

        private val NO_SPEND_DAY_OFFSETS = setOf(17L, 41L, 67L, 93L, 121L, 155L)

        private val EXPENSE_NOTES =
            listOf(
                "Cà phê sáng",
                "Cơm trưa văn phòng",
                "Đi chợ",
                "Xăng xe",
                "Tiền điện",
                "Siêu thị cuối tuần",
                "Ăn tối",
                "Grab đi làm",
                "Mua sách",
                "Thuốc cảm",
            )

        private val INCOME_NOTES =
            listOf(
                "Lương tháng",
                "Thưởng dự án",
                "Hoàn tiền mua sắm",
                "Thu nhập phụ",
            )

        private val TRANSFER_NOTES =
            listOf(
                "Chuyển khoản tiết kiệm",
                "Rút tiền mặt",
            )

        private val DEFAULT_EXPENSE_SEEDS =
            listOf(
                "Ăn uống" to "restaurant",
                "Cà phê" to "coffee",
                "Đi lại" to "commute",
                "Nhà ở" to "home",
                "Hóa đơn" to "receipt",
                "Mua sắm" to "shopping",
                "Giải trí" to "movie",
                "Sức khỏe" to "health",
                "Học tập" to "school",
                "Khác" to "more",
            )

        private val DEFAULT_INCOME_SEEDS =
            listOf(
                "Lương" to "payments",
                "Thưởng" to "card_giftcard",
                "Thu khác" to "add_circle",
            )
    }
}

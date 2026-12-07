package com.magicpocket.app.benchmark

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.data.db.DatabaseCallback
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.YearMonth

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

            val primaryPocketId =
                ensurePrimaryPocket(
                    database = database,
                    nowMillis = nowMillis,
                )

            val zoneId = clock.zoneId()
            val today = TimeBounds.todayDate(clock)
            val (monthStart, monthEndExclusive) = TimeBounds.monthRangeMillis(YearMonth.from(today), zoneId)
            val ceilingMillis = minOf(nowMillis, monthEndExclusive - 1L).coerceAtLeast(monthStart)
            val spanMillis = (ceilingMillis - monthStart).coerceAtLeast(0L)

            database.runInTransaction {
                db.execSQL("DELETE FROM txn")

                val insertTxnStmt =
                    db.compileStatement(
                        "INSERT INTO txn " +
                            "(type, amount, pocketId, note, occurredAt, createdAt, updatedAt) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    )

                try {
                    for (i in 0 until TOTAL_TRANSACTIONS) {
                        val occurredAt =
                            if (spanMillis >= TOTAL_TRANSACTIONS) {
                                monthStart + (i.toLong() * spanMillis) / TOTAL_TRANSACTIONS
                            } else {
                                val safeSpan =
                                    minOf(TOTAL_TRANSACTIONS.toLong(), monthEndExclusive - 1L - monthStart)
                                        .coerceAtLeast(1L)
                                monthStart + (i.toLong() * safeSpan) / TOTAL_TRANSACTIONS
                            }

                        val bucket = i % 100
                        val type: TransactionType
                        val amount: Long
                        val note: String?

                        when {
                            bucket < 80 -> {
                                type = TransactionType.EXPENSE
                                amount = ((i % 45) + 1) * 5_000L + 10_000L
                                note =
                                    if (i % 5 == 0) {
                                        null
                                    } else {
                                        EXPENSE_NOTES[i % EXPENSE_NOTES.size]
                                    }
                            }

                            bucket < 95 -> {
                                type = TransactionType.INCOME
                                amount = ((i % 20) + 1) * 150_000L
                                note =
                                    if (i % 4 == 0) {
                                        null
                                    } else {
                                        INCOME_NOTES[i % INCOME_NOTES.size]
                                    }
                            }

                            else -> {
                                type = TransactionType.ADJUSTMENT
                                amount = if (i % 2 == 0) 25_000L else -15_000L
                                note = "Điều chỉnh đối chiếu số dư"
                            }
                        }

                        insertTxnStmt.bindString(1, type.name)
                        insertTxnStmt.bindLong(2, amount)
                        insertTxnStmt.bindLong(3, primaryPocketId)
                        if (note != null) {
                            insertTxnStmt.bindString(4, note)
                        } else {
                            insertTxnStmt.bindNull(4)
                        }
                        insertTxnStmt.bindLong(5, occurredAt)
                        insertTxnStmt.bindLong(6, occurredAt)
                        insertTxnStmt.bindLong(7, occurredAt)
                        insertTxnStmt.executeInsert()
                        insertTxnStmt.clearBindings()
                    }
                } finally {
                    insertTxnStmt.close()
                }
            }

            database.invalidationTracker.refreshVersionsAsync()
        }

        resultCode = Activity.RESULT_OK
        resultData = "SEEDED:$TOTAL_TRANSACTIONS"
    }

    private suspend fun ensurePrimaryPocket(
        database: com.magicpocket.data.db.MagicPocketDatabase,
        nowMillis: Long,
    ): Long {
        val pocketDao = database.pocketDao()
        val activePockets = pocketDao.getAllOnce().filter { !it.isArchived }
        val existingPrimary =
            activePockets.firstOrNull { it.name == DatabaseCallback.DEFAULT_POCKET_NAME }
                ?: activePockets.firstOrNull()
        if (existingPrimary != null) {
            return existingPrimary.id
        }

        return pocketDao.insert(
            PocketEntity(
                name = DatabaseCallback.DEFAULT_POCKET_NAME,
                kind = PocketKind.CASH.name,
                initialBalance = 0L,
                sortOrder = 0,
                isArchived = false,
                createdAt = nowMillis,
            ),
        )
    }

    companion object {
        const val TOTAL_TRANSACTIONS = 5_020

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
    }
}

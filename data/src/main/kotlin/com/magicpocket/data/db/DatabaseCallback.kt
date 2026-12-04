package com.magicpocket.data.db

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.time.AppClock

class DatabaseCallback(
    private val clock: AppClock,
) : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        val now = clock.nowMillis()
        db.beginTransaction()
        try {
            db.execSQL(
                "INSERT INTO pocket (name, kind, initialBalance, sortOrder, isArchived, createdAt) VALUES (?, ?, ?, ?, ?, ?)",
                arrayOf<Any>(
                    DEFAULT_POCKET_NAME,
                    PocketKind.CASH.name,
                    0L,
                    0,
                    0,
                    now,
                ),
            )

            DEFAULT_EXPENSE_CATEGORIES.forEachIndexed { index, seed ->
                db.execSQL(
                    "INSERT INTO category (name, iconKey, colorIndex, kind, sortOrder, isHidden, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any>(
                        seed.name,
                        seed.iconKey,
                        index,
                        CategoryKind.EXPENSE.name,
                        index,
                        0,
                        now,
                    ),
                )
            }

            DEFAULT_INCOME_CATEGORIES.forEachIndexed { index, seed ->
                db.execSQL(
                    "INSERT INTO category (name, iconKey, colorIndex, kind, sortOrder, isHidden, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any>(
                        seed.name,
                        seed.iconKey,
                        index,
                        CategoryKind.INCOME.name,
                        index,
                        0,
                        now,
                    ),
                )
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private data class CategorySeed(
        val name: String,
        val iconKey: String,
    )

    companion object {
        const val DEFAULT_POCKET_NAME = "Tiền mặt"

        private val DEFAULT_EXPENSE_CATEGORIES =
            listOf(
                CategorySeed("Ăn uống", "restaurant"),
                CategorySeed("Cà phê", "coffee"),
                CategorySeed("Đi lại", "commute"),
                CategorySeed("Nhà ở", "home"),
                CategorySeed("Hóa đơn", "receipt"),
                CategorySeed("Mua sắm", "shopping"),
                CategorySeed("Giải trí", "movie"),
                CategorySeed("Sức khỏe", "health"),
                CategorySeed("Học tập", "school"),
                CategorySeed("Khác", "more"),
            )

        private val DEFAULT_INCOME_CATEGORIES =
            listOf(
                CategorySeed("Lương", "payments"),
                CategorySeed("Thưởng", "card_giftcard"),
                CategorySeed("Thu khác", "add_circle"),
            )
    }
}

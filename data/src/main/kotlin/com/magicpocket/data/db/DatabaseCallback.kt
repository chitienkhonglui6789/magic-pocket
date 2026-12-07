package com.magicpocket.data.db

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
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
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        const val DEFAULT_POCKET_NAME = "Tiền mặt"
    }
}

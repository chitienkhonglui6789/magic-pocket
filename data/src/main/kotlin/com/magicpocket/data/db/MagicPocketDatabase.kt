package com.magicpocket.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.magicpocket.data.db.dao.CategoryDao
import com.magicpocket.data.db.dao.DayMarkDao
import com.magicpocket.data.db.dao.PocketDao
import com.magicpocket.data.db.dao.TransactionDao
import com.magicpocket.data.db.entity.CategoryEntity
import com.magicpocket.data.db.entity.DayMarkEntity
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.domain.time.AppClock

@Database(
    entities = [
        PocketEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        DayMarkEntity::class,
    ],
    version = MagicPocketDatabase.VERSION,
    exportSchema = true,
)
abstract class MagicPocketDatabase : RoomDatabase() {
    abstract fun pocketDao(): PocketDao

    abstract fun categoryDao(): CategoryDao

    abstract fun transactionDao(): TransactionDao

    abstract fun dayMarkDao(): DayMarkDao

    companion object {
        const val VERSION = 1
        const val DATABASE_NAME = "magic_pocket.db"

        fun create(
            context: Context,
            clock: AppClock,
        ): MagicPocketDatabase =
            Room
                .databaseBuilder(
                    context.applicationContext,
                    MagicPocketDatabase::class.java,
                    DATABASE_NAME,
                ).addCallback(DatabaseCallback(clock))
                .build()

        fun createInMemory(
            context: Context,
            clock: AppClock,
        ): MagicPocketDatabase =
            Room
                .inMemoryDatabaseBuilder(
                    context.applicationContext,
                    MagicPocketDatabase::class.java,
                ).allowMainThreadQueries()
                .addCallback(DatabaseCallback(clock))
                .build()
    }
}

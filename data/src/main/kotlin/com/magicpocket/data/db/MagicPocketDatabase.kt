package com.magicpocket.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.magicpocket.data.db.dao.PocketDao
import com.magicpocket.data.db.dao.TransactionDao
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.domain.time.AppClock

@Database(
    entities = [
        PocketEntity::class,
        TransactionEntity::class,
    ],
    version = MagicPocketDatabase.VERSION,
    exportSchema = true,
)
abstract class MagicPocketDatabase : RoomDatabase() {
    abstract fun pocketDao(): PocketDao

    abstract fun transactionDao(): TransactionDao

    companion object {
        const val VERSION = 3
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(DatabaseCallback(clock))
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

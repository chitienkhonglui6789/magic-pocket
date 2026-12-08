package com.magicpocket.data.db

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.execSQL

val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            STATEMENTS.forEach(db::execSQL)
        }

        override fun migrate(connection: SQLiteConnection) {
            STATEMENTS.forEach { sql -> connection.execSQL(sql) }
        }

        private val STATEMENTS =
            listOf(
                """
                CREATE TABLE IF NOT EXISTS txn_new (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    type TEXT NOT NULL,
                    amount INTEGER NOT NULL,
                    pocketId INTEGER NOT NULL,
                    note TEXT,
                    occurredAt INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL,
                    FOREIGN KEY(pocketId) REFERENCES pocket(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
                """
                INSERT INTO txn_new (id, type, amount, pocketId, note, occurredAt, createdAt, updatedAt)
                SELECT id, type, amount, pocketId, note, occurredAt, createdAt, updatedAt
                FROM txn
                WHERE type != 'TRANSFER'
                """.trimIndent(),
                """
                INSERT INTO txn_new (type, amount, pocketId, note, occurredAt, createdAt, updatedAt)
                SELECT 'ADJUSTMENT', -amount, pocketId, note, occurredAt, createdAt, updatedAt
                FROM txn
                WHERE type = 'TRANSFER'
                """.trimIndent(),
                """
                INSERT INTO txn_new (type, amount, pocketId, note, occurredAt, createdAt, updatedAt)
                SELECT 'ADJUSTMENT', amount, toPocketId, note, occurredAt, createdAt, updatedAt
                FROM txn
                WHERE type = 'TRANSFER' AND toPocketId IS NOT NULL
                """.trimIndent(),
                "DROP TABLE txn",
                "ALTER TABLE txn_new RENAME TO txn",
                "CREATE INDEX IF NOT EXISTS index_txn_occurredAt ON txn (occurredAt)",
                "CREATE INDEX IF NOT EXISTS index_txn_pocketId_occurredAt ON txn (pocketId, occurredAt)",
                "DROP TABLE IF EXISTS category",
                "DROP TABLE IF EXISTS day_mark",
            )
    }

val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            STATEMENTS.forEach(db::execSQL)
        }

        override fun migrate(connection: SQLiteConnection) {
            STATEMENTS.forEach { sql -> connection.execSQL(sql) }
        }

        private val STATEMENTS =
            listOf(
                """
                CREATE TABLE IF NOT EXISTS pocket_new (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    initialBalance INTEGER NOT NULL DEFAULT 0,
                    sortOrder INTEGER NOT NULL,
                    isArchived INTEGER NOT NULL DEFAULT 0,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent(),
                """
                INSERT INTO pocket_new (id, name, initialBalance, sortOrder, isArchived, createdAt)
                SELECT id, name, initialBalance, sortOrder, isArchived, createdAt
                FROM pocket
                """.trimIndent(),
                "DROP TABLE pocket",
                "ALTER TABLE pocket_new RENAME TO pocket",
            )
    }

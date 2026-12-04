package com.magicpocket.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SchemaMigrationTest {
    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun `version 1 schema loads and passes Room integrity verification`() {
        val dbFile = tempDir.newFile("migration-test.db")
        val helper =
            MigrationTestHelper(
                instrumentation = InstrumentationRegistry.getInstrumentation(),
                file = dbFile,
                driver = AndroidSQLiteDriver(),
                databaseClass = MagicPocketDatabase::class,
            )

        helper.createDatabase(1).use { conn ->
            conn.exec(
                "INSERT INTO pocket (name, kind, initialBalance, sortOrder, isArchived, createdAt) " +
                    "VALUES ('Tiền mặt', 'CASH', 0, 0, 0, 1000)",
            )
            conn.exec(
                "INSERT INTO category (name, iconKey, colorIndex, kind, sortOrder, isHidden, createdAt) " +
                    "VALUES ('Ăn uống', 'restaurant', 0, 'EXPENSE', 0, 0, 1000)",
            )
            conn.exec(
                "INSERT INTO txn (type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES ('EXPENSE', 25000, 1, 1, NULL, 'bún chả', 2000, 2000, 2000)",
            )
            conn.exec(
                "INSERT INTO day_mark (dateEpochDay, kind, createdAt) VALUES (20500, 'NO_SPEND', 2000)",
            )
        }

        helper.runMigrationsAndValidate(1, emptyList()).use { validatedConn ->
            validatedConn.prepare("SELECT COUNT(*) FROM txn").use { stmt ->
                assertTrue(stmt.step())
                assertEquals(1L, stmt.getLong(0))
            }
        }
    }

    private fun SQLiteConnection.exec(sql: String) {
        prepare(sql).use { stmt -> stmt.step() }
    }
}

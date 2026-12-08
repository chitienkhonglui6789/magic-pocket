package com.magicpocket.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `migration 1 to 2 drops legacy tables and columns splits transfers and preserves exact pocket balances`() {
        val dbFile = tempDir.newFile("migration-1-to-2.db")
        val helper =
            MigrationTestHelper(
                instrumentation = InstrumentationRegistry.getInstrumentation(),
                file = dbFile,
                driver = AndroidSQLiteDriver(),
                databaseClass = MagicPocketDatabase::class,
            )

        var expectedCashBalanceBefore = 0L
        var expectedBankBalanceBefore = 0L

        helper.createDatabase(1).use { conn ->
            // 2 pockets: CASH (id=1) & BANK (id=2)
            conn.exec(
                "INSERT INTO pocket (id, name, kind, initialBalance, sortOrder, isArchived, createdAt) " +
                    "VALUES (1, 'Tiền mặt', 'CASH', 1000000, 0, 0, 1000)",
            )
            conn.exec(
                "INSERT INTO pocket (id, name, kind, initialBalance, sortOrder, isArchived, createdAt) " +
                    "VALUES (2, 'Ngân hàng', 'BANK', 5000000, 1, 0, 1000)",
            )

            // Legacy category & day_mark rows
            conn.exec(
                "INSERT INTO category (id, name, iconKey, colorIndex, kind, sortOrder, isHidden, createdAt) " +
                    "VALUES (1, 'Ăn uống', 'restaurant', 0, 'EXPENSE', 0, 0, 1000)",
            )
            conn.exec(
                "INSERT INTO category (id, name, iconKey, colorIndex, kind, sortOrder, isHidden, createdAt) " +
                    "VALUES (11, 'Lương', 'payments', 0, 'INCOME', 0, 0, 1000)",
            )
            conn.exec(
                "INSERT INTO day_mark (dateEpochDay, kind, createdAt) VALUES (20500, 'NO_SPEND', 2000)",
            )

            // All 4 v1 transaction types: EXPENSE, INCOME, TRANSFER, ADJUSTMENT
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (1, 'EXPENSE', 150000, 1, 1, NULL, 'bún chả', 10000, 10000, 10000)",
            )
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (2, 'INCOME', 2000000, 11, 2, NULL, 'lương tháng 3', 20000, 20000, 20000)",
            )
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (3, 'TRANSFER', 500000, NULL, 2, 1, 'rút tiền mặt', 30000, 30000, 30000)",
            )
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (4, 'ADJUSTMENT', -25000, NULL, 1, NULL, 'kiểm đếm', 40000, 40000, 40000)",
            )

            expectedCashBalanceBefore = computeV1PocketBalance(conn, pocketId = 1L)
            expectedBankBalanceBefore = computeV1PocketBalance(conn, pocketId = 2L)
            assertEquals(1_325_000L, expectedCashBalanceBefore)
            assertEquals(6_500_000L, expectedBankBalanceBefore)
        }

        helper.runMigrationsAndValidate(2, listOf(MIGRATION_1_2)).use { v2Conn ->
            // 1. category and day_mark tables are dropped
            val legacyTables = mutableListOf<String>()
            v2Conn
                .prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('category', 'day_mark')")
                .use { stmt ->
                    while (stmt.step()) {
                        legacyTables += stmt.getText(0)
                    }
                }
            assertTrue("Expected legacy tables dropped, found $legacyTables", legacyTables.isEmpty())

            // 2. categoryId and toPocketId removed from txn; expected v2 columns and indices exist
            val txnColumns = mutableListOf<String>()
            v2Conn.prepare("PRAGMA table_info(txn)").use { stmt ->
                while (stmt.step()) {
                    txnColumns += stmt.getText(1)
                }
            }
            assertEquals(
                listOf("id", "type", "amount", "pocketId", "note", "occurredAt", "createdAt", "updatedAt"),
                txnColumns,
            )
            assertFalse("categoryId" in txnColumns)
            assertFalse("toPocketId" in txnColumns)

            val txnIndices = mutableSetOf<String>()
            v2Conn.prepare("PRAGMA index_list(txn)").use { stmt ->
                while (stmt.step()) {
                    txnIndices += stmt.getText(1)
                }
            }
            assertTrue("index_txn_occurredAt" in txnIndices)
            assertTrue("index_txn_pocketId_occurredAt" in txnIndices)

            // 3. TRANSFER split into 2 ADJUSTMENT rows (-amount on source, +amount on dest) keeping note & time
            data class MigratedTxn(
                val id: Long,
                val type: String,
                val amount: Long,
                val pocketId: Long,
                val note: String?,
                val occurredAt: Long,
            )

            val rows = mutableListOf<MigratedTxn>()
            v2Conn
                .prepare("SELECT id, type, amount, pocketId, note, occurredAt FROM txn ORDER BY occurredAt ASC, id ASC")
                .use { stmt ->
                    while (stmt.step()) {
                        rows +=
                            MigratedTxn(
                                id = stmt.getLong(0),
                                type = stmt.getText(1),
                                amount = stmt.getLong(2),
                                pocketId = stmt.getLong(3),
                                note = if (stmt.isNull(4)) null else stmt.getText(4),
                                occurredAt = stmt.getLong(5),
                            )
                    }
                }

            assertEquals(5, rows.size)
            assertTrue(rows.none { it.type == "TRANSFER" })

            assertEquals(MigratedTxn(1L, "EXPENSE", 150_000L, 1L, "bún chả", 10_000L), rows[0])
            assertEquals(MigratedTxn(2L, "INCOME", 2_000_000L, 2L, "lương tháng 3", 20_000L), rows[1])

            val transferAdjustments = rows.filter { it.occurredAt == 30_000L }
            assertEquals(2, transferAdjustments.size)
            val outgoing = transferAdjustments.first { it.pocketId == 2L }
            val incoming = transferAdjustments.first { it.pocketId == 1L }
            assertEquals("ADJUSTMENT", outgoing.type)
            assertEquals(-500_000L, outgoing.amount)
            assertEquals("rút tiền mặt", outgoing.note)
            assertEquals("ADJUSTMENT", incoming.type)
            assertEquals(500_000L, incoming.amount)
            assertEquals("rút tiền mặt", incoming.note)

            assertEquals(MigratedTxn(4L, "ADJUSTMENT", -25_000L, 1L, "kiểm đếm", 40_000L), rows[4])

            // 4. Pocket balances match identically before and after MIGRATION_1_2
            val cashBalanceAfter = computeV2PocketBalance(v2Conn, pocketId = 1L)
            val bankBalanceAfter = computeV2PocketBalance(v2Conn, pocketId = 2L)
            assertEquals(expectedCashBalanceBefore, cashBalanceAfter)
            assertEquals(expectedBankBalanceBefore, bankBalanceAfter)
        }
    }

    @Test
    fun `migration 1 to 2 handles null notes multiple transfers between same pockets and null toPocketId`() {
        val dbFile = tempDir.newFile("migration-1-to-2-edges.db")
        val helper =
            MigrationTestHelper(
                instrumentation = InstrumentationRegistry.getInstrumentation(),
                file = dbFile,
                driver = AndroidSQLiteDriver(),
                databaseClass = MagicPocketDatabase::class,
            )

        var expectedP1Before = 0L
        var expectedP2Before = 0L

        helper.createDatabase(1).use { conn ->
            conn.exec(
                "INSERT INTO pocket (id, name, kind, initialBalance, sortOrder, isArchived, createdAt) " +
                    "VALUES (1, 'Tiền mặt', 'CASH', 1000000, 0, 0, 1000)",
            )
            conn.exec(
                "INSERT INTO pocket (id, name, kind, initialBalance, sortOrder, isArchived, createdAt) " +
                    "VALUES (2, 'Ngân hàng', 'BANK', 5000000, 1, 0, 1000)",
            )

            // Non-transfer row with higher ID=100 to verify autoincrement doesn't collide
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (100, 'EXPENSE', 10000, NULL, 1, NULL, 'giữ ID', 5000, 5000, 5000)",
            )
            // Transfer 1->2 with NULL note
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (1, 'TRANSFER', 200000, NULL, 1, 2, NULL, 10000, 10000, 10000)",
            )
            // Transfer 1->2 again with non-null note
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (2, 'TRANSFER', 300000, NULL, 1, 2, 'lần 2', 20000, 20000, 20000)",
            )
            // Transfer 2->1 reverse direction
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (3, 'TRANSFER', 150000, NULL, 2, 1, 'hoàn lại', 30000, 30000, 30000)",
            )
            // Degenerate v1 transfer with NULL toPocketId
            conn.exec(
                "INSERT INTO txn (id, type, amount, categoryId, pocketId, toPocketId, " +
                    "note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (4, 'TRANSFER', 50000, NULL, 1, NULL, 'mất liên kết', 40000, 40000, 40000)",
            )

            expectedP1Before = computeV1PocketBalance(conn, pocketId = 1L)
            expectedP2Before = computeV1PocketBalance(conn, pocketId = 2L)
            // P1: 1_000_000 - 10_000 - 200_000 - 300_000 + 150_000 - 50_000 = 590_000
            // P2: 5_000_000 + 200_000 + 300_000 - 150_000 = 5_350_000
            assertEquals(590_000L, expectedP1Before)
            assertEquals(5_350_000L, expectedP2Before)
        }

        helper.runMigrationsAndValidate(2, listOf(MIGRATION_1_2)).use { v2Conn ->
            assertEquals(expectedP1Before, computeV2PocketBalance(v2Conn, pocketId = 1L))
            assertEquals(expectedP2Before, computeV2PocketBalance(v2Conn, pocketId = 2L))

            val rowCount: Int
            v2Conn.prepare("SELECT COUNT(*) FROM txn").use { stmt ->
                assertTrue(stmt.step())
                rowCount = stmt.getLong(0).toInt()
            }
            // 1 non-transfer + 3*2 paired adjustments + 1 outgoing-only adjustment = 8 rows
            assertEquals(8, rowCount)

            val distinctIds: Int
            v2Conn.prepare("SELECT COUNT(DISTINCT id) FROM txn").use { stmt ->
                assertTrue(stmt.step())
                distinctIds = stmt.getLong(0).toInt()
            }
            assertEquals(8, distinctIds)

            // Null note preserved on the split pair from id=1
            var nullNoteCount = 0
            v2Conn.prepare("SELECT COUNT(*) FROM txn WHERE occurredAt = 10000 AND note IS NULL").use { stmt ->
                assertTrue(stmt.step())
                nullNoteCount = stmt.getLong(0).toInt()
            }
            assertEquals(2, nullNoteCount)
        }
    }

    @Test
    fun `migration 2 to 3 drops kind column from pocket and preserves all rows`() {
        val dbFile = tempDir.newFile("migration-2-to-3.db")
        val helper =
            MigrationTestHelper(
                instrumentation = InstrumentationRegistry.getInstrumentation(),
                file = dbFile,
                driver = AndroidSQLiteDriver(),
                databaseClass = MagicPocketDatabase::class,
            )

        helper.createDatabase(2).use { conn ->
            conn.exec(
                "INSERT INTO pocket (id, name, kind, initialBalance, sortOrder, isArchived, createdAt) " +
                    "VALUES (1, 'Tiền mặt', 'CASH', 1000000, 0, 0, 1000)",
            )
            conn.exec(
                "INSERT INTO pocket (id, name, kind, initialBalance, sortOrder, isArchived, createdAt) " +
                    "VALUES (2, 'Ngân hàng', 'BANK', 5000000, 1, 1, 2000)",
            )
            conn.exec(
                "INSERT INTO txn (id, type, amount, pocketId, note, occurredAt, createdAt, updatedAt) " +
                    "VALUES (1, 'EXPENSE', 50000, 1, 'cà phê', 3000, 3000, 3000)",
            )
        }

        helper.runMigrationsAndValidate(3, listOf(MIGRATION_2_3)).use { v3Conn ->
            val pocketColumns = mutableListOf<String>()
            v3Conn.prepare("PRAGMA table_info(pocket)").use { stmt ->
                while (stmt.step()) {
                    pocketColumns += stmt.getText(1)
                }
            }
            assertFalse(pocketColumns.contains("kind"))
            assertEquals(
                listOf("id", "name", "initialBalance", "sortOrder", "isArchived", "createdAt"),
                pocketColumns,
            )

            assertEquals(950_000L, computeV2PocketBalance(v3Conn, pocketId = 1L))
            assertEquals(5_000_000L, computeV2PocketBalance(v3Conn, pocketId = 2L))
        }
    }

    private fun computeV1PocketBalance(
        conn: SQLiteConnection,
        pocketId: Long,
    ): Long {
        val sql =
            """
            SELECT p.initialBalance
                 + COALESCE((
                     SELECT SUM(
                         CASE type
                             WHEN 'INCOME' THEN amount
                             WHEN 'EXPENSE' THEN -amount
                             WHEN 'TRANSFER' THEN -amount
                             WHEN 'ADJUSTMENT' THEN amount
                             ELSE 0
                         END
                     )
                     FROM txn WHERE pocketId = p.id
                 ), 0)
                 + COALESCE((
                     SELECT SUM(amount)
                     FROM txn WHERE type = 'TRANSFER' AND toPocketId = p.id
                 ), 0)
            FROM pocket p WHERE p.id = ?
            """.trimIndent()
        conn.prepare(sql).use { stmt ->
            stmt.bindLong(1, pocketId)
            assertTrue(stmt.step())
            return stmt.getLong(0)
        }
    }

    private fun computeV2PocketBalance(
        conn: SQLiteConnection,
        pocketId: Long,
    ): Long {
        val sql =
            """
            SELECT p.initialBalance + COALESCE((
                SELECT SUM(
                    CASE type
                        WHEN 'INCOME' THEN amount
                        WHEN 'EXPENSE' THEN -amount
                        WHEN 'ADJUSTMENT' THEN amount
                        ELSE 0
                    END
                )
                FROM txn WHERE pocketId = p.id
            ), 0)
            FROM pocket p WHERE p.id = ?
            """.trimIndent()
        conn.prepare(sql).use { stmt ->
            stmt.bindLong(1, pocketId)
            assertTrue(stmt.step())
            return stmt.getLong(0)
        }
    }

    private fun SQLiteConnection.exec(sql: String) {
        prepare(sql).use { stmt -> stmt.step() }
    }
}

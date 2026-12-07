package com.magicpocket.data.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.data.testutil.DataTestClock
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.TransactionType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CsvExporterTest {
    private lateinit var clock: DataTestClock
    private lateinit var database: MagicPocketDatabase
    private lateinit var csvExporter: CsvExporter

    @Before
    fun setUp() {
        clock = DataTestClock()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = MagicPocketDatabase.createInMemory(context, clock)
        csvExporter =
            CsvExporter(
                transactionDao = database.transactionDao(),
                pocketDao = database.pocketDao(),
                clock = clock,
                ioDispatcher = UnconfinedTestDispatcher(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `exports UTF-8 BOM CRLF 6-column header formula neutralization and RFC 4180 quoting`() =
        runTest {
            val zone = clock.zoneId()
            val t1 =
                LocalDateTime
                    .of(2026, 3, 16, 8, 5)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            val t2 =
                LocalDateTime
                    .of(2026, 3, 16, 12, 30)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            val t3 =
                LocalDateTime
                    .of(2026, 3, 16, 18, 45)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

            val bankId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "+Ví, \"Ngân hàng\"",
                        kind = PocketKind.BANK.name,
                        initialBalance = 0L,
                        sortOrder = 1,
                        isArchived = false,
                        createdAt = t1,
                    ),
                )

            database.transactionDao().insertAll(
                listOf(
                    TransactionEntity(1L, TransactionType.EXPENSE.name, 25_000L, 1L, "=SUM(A1:A2)", t1, t1, t1),
                    TransactionEntity(2L, TransactionType.INCOME.name, 50_000L, 1L, "-thưởng, \"tốt\"", t2, t2, t2),
                    TransactionEntity(
                        3L,
                        TransactionType.ADJUSTMENT.name,
                        -300_000L,
                        bankId,
                        "@điều\tchỉnh",
                        t3,
                        t3,
                        t3,
                    ),
                ),
            )

            val out = ByteArrayOutputStream()
            val result = csvExporter.exportToStream(t1 - 1_000L, t3 + 1_000L, out)
            assertTrue(result is AppResult.Success)

            val bytes = out.toByteArray()
            assertEquals(0xEF.toByte(), bytes[0])
            assertEquals(0xBB.toByte(), bytes[1])
            assertEquals(0xBF.toByte(), bytes[2])

            val content = out.toString(Charsets.UTF_8.name())
            assertTrue(content.startsWith(CsvExporter.UTF8_BOM))
            assertTrue(content.contains("\r\n"))

            val lines = content.removePrefix(CsvExporter.UTF8_BOM).split("\r\n").filter { it.isNotEmpty() }
            assertEquals(4, lines.size)
            assertEquals("date,time,type,amount_vnd,pocket,note", lines[0])
            assertEquals("2026-03-16,08:05,EXPENSE,25000,Tiền mặt,'=SUM(A1:A2)", lines[1])
            assertEquals("2026-03-16,12:30,INCOME,50000,Tiền mặt,\"'-thưởng, \"\"tốt\"\"\"", lines[2])
            assertEquals(
                "2026-03-16,18:45,ADJUSTMENT,-300000,\"'+Ví, \"\"Ngân hàng\"\"\",'@điều\tchỉnh",
                lines[3],
            )
        }

    @Test
    fun `neutralizeFormula escapes all dangerous spreadsheet prefixes`() {
        assertEquals("'=1+1", CsvExporter.neutralizeFormula("=1+1"))
        assertEquals("'+100", CsvExporter.neutralizeFormula("+100"))
        assertEquals("'-100", CsvExporter.neutralizeFormula("-100"))
        assertEquals("'@cmd", CsvExporter.neutralizeFormula("@cmd"))
        assertEquals("'\tcmd", CsvExporter.neutralizeFormula("\tcmd"))
        assertEquals("'\rcmd", CsvExporter.neutralizeFormula("\rcmd"))
        assertEquals("Cà phê sáng", CsvExporter.neutralizeFormula("Cà phê sáng"))
    }

    @Test
    fun `embedded newlines and quotes inside note are RFC 4180 quoted`() =
        runTest {
            val t1 =
                LocalDateTime
                    .of(2026, 3, 16, 9, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()
            database.transactionDao().insert(
                TransactionEntity(
                    id = 0L,
                    type = TransactionType.EXPENSE.name,
                    amount = 30_000L,
                    pocketId = 1L,
                    note = "dòng 1\ndòng \"2\"",
                    occurredAt = t1,
                    createdAt = t1,
                    updatedAt = t1,
                ),
            )
            val csv = csvExporter.exportToString(t1 - 1_000L, t1 + 1_000L).removePrefix(CsvExporter.UTF8_BOM)
            assertEquals(
                "date,time,type,amount_vnd,pocket,note\r\n" +
                    "2026-03-16,09:00,EXPENSE,30000,Tiền mặt,\"dòng 1\ndòng \"\"2\"\"\"\r\n",
                csv,
            )
        }

    @Test
    fun `exportToStream neutralizes all 6 formula prefixes in both pocket and note`() =
        runTest {
            val t =
                LocalDateTime
                    .of(2026, 3, 16, 10, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()
            val prefixes = listOf("=", "+", "-", "@", "\t", "\r")
            prefixes.forEachIndexed { idx, prefix ->
                val pocketId =
                    database.pocketDao().insert(
                        PocketEntity(
                            name = "${prefix}Pocket$idx",
                            kind = PocketKind.OTHER.name,
                            initialBalance = 0L,
                            sortOrder = idx + 1,
                            isArchived = false,
                            createdAt = t,
                        ),
                    )
                database.transactionDao().insert(
                    TransactionEntity(
                        id = 0L,
                        type = TransactionType.EXPENSE.name,
                        amount = 10_000L,
                        pocketId = pocketId,
                        note = "${prefix}Note$idx",
                        occurredAt = t + idx * 1_000L,
                        createdAt = t,
                        updatedAt = t,
                    ),
                )
            }

            val out = ByteArrayOutputStream()
            assertTrue(csvExporter.exportToStream(t - 1_000L, t + 10_000L, out) is AppResult.Success)
            val content = out.toString(Charsets.UTF_8.name()).removePrefix(CsvExporter.UTF8_BOM)
            prefixes.forEachIndexed { idx, prefix ->
                val expectedPrefix = "'$prefix"
                assertTrue(
                    "Missing neutralized pocket for prefix ${prefix.replace("\r", "\\r")}",
                    content.contains("${expectedPrefix}Pocket$idx"),
                )
                assertTrue(
                    "Missing neutralized note for prefix ${prefix.replace("\r", "\\r")}",
                    content.contains("${expectedPrefix}Note$idx"),
                )
            }
        }
}

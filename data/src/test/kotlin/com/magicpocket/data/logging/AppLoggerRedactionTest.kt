package com.magicpocket.data.logging

import com.magicpocket.data.testutil.DataTestClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppLoggerRedactionTest {
    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun `redact strips sensitive financial fields amounts and notes`() {
        val raw = "Failed save amount=250000 note=\"cà phê sáng\" pocket:Tiền mặt 1.5tr 500k"
        val redacted = AppLogger.redact(raw)

        assertFalse(redacted.contains("250000"))
        assertFalse(redacted.contains("cà phê sáng"))
        assertFalse(redacted.contains("Tiền mặt"))
        assertFalse(redacted.contains("1.5tr"))
        assertFalse(redacted.contains("500k"))
        assertTrue(redacted.contains("[REDACTED]"))

        val unquotedMultiWord =
            AppLogger.redact("pocket:Tiền mặt note:ăn phở bò pocketName=Ví MoMo, balance=1500000")
        assertFalse(unquotedMultiWord.contains("Tiền mặt"))
        assertFalse(unquotedMultiWord.contains("ăn phở bò"))
        assertFalse(unquotedMultiWord.contains("Ví MoMo"))
        assertFalse(unquotedMultiWord.contains("1500000"))
    }

    @Test
    fun `localLogRepositoryImpl does not block on construction when reading disk`() =
        runTest {
            val clock = DataTestClock()
            val filesDir = tempDir.newFolder("lazy_logs")
            val logFile = java.io.File(filesDir, LocalLogRepositoryImpl.FILE_NAME)
            logFile.writeText("[]")
            val ioDispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
            val repo = LocalLogRepositoryImpl(filesDir, clock, ioDispatcher)
            // Modify disk AFTER construction; if construction didn't read disk, observeLogs() sees the update
            logFile.writeText(
                """[{"id":"1","timestampMillis":100,"tag":"T","errorCode":"E","exceptionName":"Ex"}]""",
            )
            val entries = repo.observeLogs().first()
            assertEquals(1, entries.size)
            assertEquals("E", entries.first().errorCode)
        }

    @Test
    fun `localLogRepositoryImpl persists redacted entries and caps ring buffer at 50`() =
        runTest {
            val clock = DataTestClock()
            val filesDir = tempDir.newFolder("logs")
            val repo = LocalLogRepositoryImpl(filesDir, clock, UnconfinedTestDispatcher())
            val logger = AppLogger(repo)

            for (i in 1..60) {
                clock.setNowMillis(1_000_000L + i)
                logger.e(
                    tag = "Pocket=$i",
                    errorCode = "ERR_$i amount=99000 note='bí mật $i'",
                    exceptionNameFallback(i),
                )
            }

            val entries = repo.observeLogs().first()
            assertEquals(LocalLogRepositoryImpl.MAX_ENTRIES, entries.size)
            assertEquals(1_000_011L, entries.first().timestampMillis)
            assertEquals(1_000_060L, entries.last().timestampMillis)
            entries.forEach { entry ->
                assertFalse(entry.errorCode.contains("99000"))
                assertFalse(entry.errorCode.contains("bí mật"))
                assertFalse(entry.tag.any { it.isDigit() })
            }

            // Reload from disk verifies persistence
            val reloaded = LocalLogRepositoryImpl(filesDir, clock, UnconfinedTestDispatcher())
            assertEquals(LocalLogRepositoryImpl.MAX_ENTRIES, reloaded.observeLogs().first().size)

            reloaded.clear()
            assertTrue(reloaded.observeLogs().first().isEmpty())
        }

    private fun exceptionNameFallback(index: Int): Throwable =
        if (index % 2 == 0) IllegalStateException("amount=12345") else IllegalArgumentException("note='secret'")
}

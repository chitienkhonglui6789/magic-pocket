package com.magicpocket.data.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.entity.DayMarkEntity
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.data.preferences.PreferencesDataStore
import com.magicpocket.data.testutil.DataTestClock
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.BackupError
import com.magicpocket.domain.model.DayMarkKind
import com.magicpocket.domain.model.EntryDraft
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.TransactionType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupAndRestoreTest {
    @get:Rule
    val tempDir = TemporaryFolder()

    private lateinit var clock: DataTestClock
    private lateinit var database: MagicPocketDatabase
    private lateinit var prefsStore: PreferencesDataStore
    private lateinit var safetyStore: SafetyBackupStore
    private lateinit var backupManager: BackupManager
    private lateinit var filesDir: File

    private val testJson =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    @Before
    fun setUp() {
        clock = DataTestClock()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = MagicPocketDatabase.createInMemory(context, clock)
        val dsFile = File(tempDir.newFolder("ds"), "prefs.preferences_pb")
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = TestScope(UnconfinedTestDispatcher()),
                produceFile = { dsFile },
            )
        prefsStore = PreferencesDataStore(dataStore)
        filesDir = tempDir.newFolder("files")
        safetyStore = SafetyBackupStore(filesDir, clock)
        backupManager =
            BackupManager(
                database = database,
                pocketDao = database.pocketDao(),
                categoryDao = database.categoryDao(),
                transactionDao = database.transactionDao(),
                dayMarkDao = database.dayMarkDao(),
                preferencesRepository = prefsStore,
                safetyBackupStore = safetyStore,
                clock = clock,
                appVersion = "1.0.0",
                ioDispatcher = UnconfinedTestDispatcher(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `full multi-table round-trip preserves data and excludes local security settings`() =
        runTest {
            val now = clock.nowMillis()
            val bankId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "Ngân hàng",
                        kind = PocketKind.BANK.name,
                        initialBalance = 3_000_000L,
                        sortOrder = 1,
                        isArchived = false,
                        createdAt = now,
                    ),
                )
            database.transactionDao().insertAll(
                listOf(
                    TransactionEntity(
                        1L,
                        TransactionType.EXPENSE.name,
                        45_000L,
                        1L,
                        1L,
                        null,
                        "cơm",
                        now,
                        now,
                        now,
                    ),
                    TransactionEntity(
                        2L,
                        TransactionType.TRANSFER.name,
                        500_000L,
                        null,
                        bankId,
                        1L,
                        null,
                        now,
                        now,
                        now,
                    ),
                    TransactionEntity(
                        3L,
                        TransactionType.ADJUSTMENT.name,
                        -10_000L,
                        null,
                        1L,
                        null,
                        "lệch",
                        now,
                        now,
                        now,
                    ),
                ),
            )
            database.dayMarkDao().upsert(DayMarkEntity(20_528L, DayMarkKind.NO_SPEND.name, now))

            prefsStore.update {
                it.copy(
                    unit = AmountUnit.D,
                    monthlyBudget = Money(6_000_000L),
                    reminderEnabled = true,
                    reminderMinuteOfDay = 20 * 60,
                    soundOnSave = true,
                    hapticsEnabled = false,
                    lockEnabled = true,
                    lockTimeoutSec = 60,
                    pinHash = "secret-hash",
                    pinSalt = "secret-salt",
                    draft = EntryDraft("25", TransactionType.EXPENSE, 1L, 1L, null, "draft", now),
                )
            }

            val output = ByteArrayOutputStream()
            val exportRes = backupManager.exportToStream(output)
            assertTrue(exportRes is AppResult.Success)
            val exportedJson = output.toString(Charsets.UTF_8.name())

            assertFalse(exportedJson.contains("secret-hash"))
            assertFalse(exportedJson.contains("secret-salt"))
            assertFalse(exportedJson.contains("lockEnabled"))
            assertFalse(exportedJson.contains("lockTimeoutSec"))
            assertFalse(exportedJson.contains("pinHash"))
            assertFalse(exportedJson.contains("pinSalt"))
            assertFalse(exportedJson.contains("draft"))

            val expectedPockets = database.pocketDao().getAllOnce()
            val expectedCategories = database.categoryDao().getAllOnce()
            val expectedTxns = database.transactionDao().getAllOnce()
            val expectedMarks = database.dayMarkDao().getAllOnce()

            // Wipe/mutate DB and set different local PIN/lock settings on target device
            database.transactionDao().deleteAll()
            database.dayMarkDao().deleteAll()
            database.pocketDao().insert(
                PocketEntity(
                    name = "Temp",
                    kind = PocketKind.OTHER.name,
                    initialBalance = 0L,
                    sortOrder = 9,
                    isArchived = false,
                    createdAt = now,
                ),
            )
            prefsStore.update {
                it.copy(
                    unit = AmountUnit.K,
                    monthlyBudget = null,
                    lockEnabled = true,
                    lockTimeoutSec = 120,
                    pinHash = "target-pin-hash",
                    pinSalt = "target-pin-salt",
                )
            }

            val inputBytes = exportedJson.toByteArray(Charsets.UTF_8)
            val preparedRes = backupManager.prepareRestoreFromStream(ByteArrayInputStream(inputBytes))
            assertTrue(preparedRes is AppResult.Success)
            val prepared = (preparedRes as AppResult.Success).value
            assertEquals(3, prepared.summary.transactionCount)
            assertEquals(2, prepared.summary.pocketCount)

            val restoreRes = backupManager.executeRestore(prepared)
            assertTrue(restoreRes is AppResult.Success)

            assertEquals(expectedPockets, database.pocketDao().getAllOnce())
            assertEquals(expectedCategories, database.categoryDao().getAllOnce())
            assertEquals(expectedTxns, database.transactionDao().getAllOnce())
            assertEquals(expectedMarks, database.dayMarkDao().getAllOnce())

            val restoredPrefs = prefsStore.getSnapshot()
            assertEquals(AmountUnit.D, restoredPrefs.unit)
            assertEquals(Money(6_000_000L), restoredPrefs.monthlyBudget)
            assertTrue(restoredPrefs.reminderEnabled)
            assertEquals(20 * 60, restoredPrefs.reminderMinuteOfDay)
            assertTrue(restoredPrefs.soundOnSave)
            assertFalse(restoredPrefs.hapticsEnabled)
            // Local PIN & lock preserved
            assertTrue(restoredPrefs.lockEnabled)
            assertEquals(120, restoredPrefs.lockTimeoutSec)
            assertEquals("target-pin-hash", restoredPrefs.pinHash)
            assertEquals("target-pin-salt", restoredPrefs.pinSalt)
            assertNull(restoredPrefs.draft)
        }

    @Test
    fun `rejects corrupted json checksum mismatch unsupported version schema too new and invalid integrity`() =
        runTest {
            val validJson = (backupManager.createBackupJson() as AppResult.Success).value
            val validPayload = testJson.decodeFromString(BackupPayloadV1.serializer(), validJson)

            assertBackupError("{not-json", BackupError.INVALID_FORMAT)

            val wrongFormat = validJson.replace("\"magicpocket-backup\"", "\"other-app\"")
            assertBackupError(wrongFormat, BackupError.INVALID_FORMAT)

            val wrongVersion = validJson.replace("\"version\":1", "\"version\":2")
            assertBackupError(wrongVersion, BackupError.UNSUPPORTED_VERSION)

            val schemaTooNew = validJson.replace("\"schemaVersion\":1", "\"schemaVersion\":99")
            assertBackupError(schemaTooNew, BackupError.SCHEMA_TOO_NEW)

            val tamperedChecksum = validJson.replace("Tiền mặt", "Tiền giấy")
            assertBackupError(tamperedChecksum, BackupError.CHECKSUM_MISMATCH)

            // Re-sign helper for semantic validation failures
            fun resign(data: BackupDataV1): String {
                val payload =
                    validPayload.copy(
                        checksum = BackupChecksum.computeDataChecksum(data),
                        data = data,
                    )
                return testJson.encodeToString(BackupPayloadV1.serializer(), payload)
            }

            // Broken FK pocketId
            val brokenFk =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "EXPENSE", 25_000L, 1L, 999L, null, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resign(brokenFk), BackupError.BROKEN_REFERENCE)

            // Zero active pockets
            val noActivePockets =
                validPayload.data.copy(
                    pockets = validPayload.data.pockets.map { it.copy(isArchived = true) },
                )
            assertBackupError(resign(noActivePockets), BackupError.BROKEN_REFERENCE)

            // Invalid amount 0 for EXPENSE and ADJUSTMENT
            val zeroExpense =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(
                                1L,
                                "EXPENSE",
                                0L,
                                1L,
                                1L,
                                null,
                                null,
                                1000L,
                                1000L,
                                1000L,
                            ),
                        ),
                )
            assertBackupError(resign(zeroExpense), BackupError.INVALID_FORMAT)

            val zeroAdj =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(
                                1L,
                                "ADJUSTMENT",
                                0L,
                                null,
                                1L,
                                null,
                                null,
                                1000L,
                                1000L,
                                1000L,
                            ),
                        ),
                )
            assertBackupError(resign(zeroAdj), BackupError.INVALID_FORMAT)

            // Note > 200 chars
            val longNote =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(
                                1L,
                                "EXPENSE",
                                10_000L,
                                1L,
                                1L,
                                null,
                                "x".repeat(201),
                                1000L,
                                1000L,
                                1000L,
                            ),
                        ),
                )
            assertBackupError(resign(longNote), BackupError.INVALID_FORMAT)

            // Category kind mismatch (EXPENSE txn pointing to INCOME category id 11)
            val kindMismatch =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "EXPENSE", 10_000L, 11L, 1L, null, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resign(kindMismatch), BackupError.INVALID_FORMAT)

            // Category kind mismatch (INCOME txn pointing to EXPENSE category id 1)
            val incomeKindMismatch =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "INCOME", 10_000L, 1L, 1L, null, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resign(incomeKindMismatch), BackupError.INVALID_FORMAT)

            // Long.MIN_VALUE adjustment amount must not overflow abs()
            val minLongAdj =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(
                                1L,
                                "ADJUSTMENT",
                                Long.MIN_VALUE,
                                null,
                                1L,
                                null,
                                null,
                                1000L,
                                1000L,
                                1000L,
                            ),
                        ),
                )
            assertBackupError(resign(minLongAdj), BackupError.INVALID_FORMAT)

            // Transfer with toPocketId == pocketId or non-null categoryId
            val samePocketTransfer =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "TRANSFER", 10_000L, null, 1L, 1L, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resign(samePocketTransfer), BackupError.INVALID_FORMAT)

            val pocket2 = BackupPocketDto(2L, "Bank", PocketKind.BANK.name, 0L, 1, false, 1000L)
            val transferWithCategory =
                validPayload.data.copy(
                    pockets = validPayload.data.pockets + pocket2,
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "TRANSFER", 10_000L, 1L, 1L, 2L, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resign(transferWithCategory), BackupError.INVALID_FORMAT)

            // Non-primitive JSON header fields
            assertBackupError("""{"format":{}}""", BackupError.INVALID_FORMAT)
            assertBackupError("""{"format":"magicpocket-backup","version":[]}""", BackupError.INVALID_FORMAT)
            assertBackupError(
                """{"format":"magicpocket-backup","version":1,"schemaVersion":"1"}""",
                BackupError.INVALID_FORMAT,
            )
            assertBackupError(
                """{"format":"magicpocket-backup","version":1,"schemaVersion":1,"checksum":123}""",
                BackupError.INVALID_FORMAT,
            )
            assertBackupError(
                """{"format":"magicpocket-backup","version":1,"schemaVersion":1,"checksum":"sha256:00","data":[]}""",
                BackupError.INVALID_FORMAT,
            )
        }

    @Test
    fun `mid-transaction failure rolls back preserving existing data and prunes old safety backups`() =
        runTest {
            val now = clock.nowMillis()
            database.transactionDao().insert(
                TransactionEntity(
                    0L,
                    TransactionType.EXPENSE.name,
                    75_000L,
                    1L,
                    1L,
                    null,
                    "dữ liệu gốc",
                    now,
                    now,
                    now,
                ),
            )
            val originalPockets = database.pocketDao().getAllOnce()
            val originalTxns = database.transactionDao().getAllOnce()

            // Create an old (> 7 days) and a recent safety backup
            val oldBackupClock = DataTestClock(initialMillis = now - 8L * 86_400_000L)
            val oldStore = SafetyBackupStore(filesDir, oldBackupClock)
            val oldFile = oldStore.writePreRestoreBackup("{}")
            assertTrue(oldFile.exists())

            // Construct a PreparedRestore whose transaction violates SQLite FK constraint at insert time
            val validJson = (backupManager.createBackupJson() as AppResult.Success).value
            val basePayload = testJson.decodeFromString(BackupPayloadV1.serializer(), validJson)
            val invalidPayload =
                basePayload.copy(
                    data =
                        basePayload.data.copy(
                            transactions =
                                listOf(
                                    BackupTransactionDto(
                                        id = 10L,
                                        type = "EXPENSE",
                                        amount = 10_000L,
                                        categoryId = 1L,
                                        pocketId = 9999L,
                                        toPocketId = null,
                                        note = "broken",
                                        occurredAt = now,
                                        createdAt = now,
                                        updatedAt = now,
                                    ),
                                ),
                        ),
                )
            val prepared =
                PreparedRestore(
                    summary = RestoreSummary(now, "1.0.0", 1, 1, 13, 0),
                    payload = invalidPayload,
                )

            val res = backupManager.executeRestore(prepared)
            assertTrue(res is AppResult.Failure)
            assertEquals(AppError.Backup(BackupError.IO_ERROR), (res as AppResult.Failure).error)

            // Existing DB data must remain untouched due to Room transaction rollback
            assertEquals(originalPockets, database.pocketDao().getAllOnce())
            assertEquals(originalTxns, database.transactionDao().getAllOnce())

            // Old >7-day safety backup was pruned and new pre-restore backup exists
            assertFalse(oldFile.exists())
            assertEquals(1, safetyStore.listBackups().size)
            val safetyElement = Json.parseToJsonElement(safetyStore.listBackups().first().readText()).jsonObject
            assertEquals("magicpocket-backup", safetyElement["format"]?.toString()?.trim('"'))
        }

    @Test
    fun `stress test 2500 transactions round-trip and checksum verification`() =
        runTest {
            val now = clock.nowMillis()
            val bankId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "Ngân hàng",
                        kind = PocketKind.BANK.name,
                        initialBalance = 10_000_000L,
                        sortOrder = 1,
                        isArchived = false,
                        createdAt = now,
                    ),
                )
            val txns =
                (1..2_500).map { i ->
                    when {
                        i % 10 == 0 -> {
                            TransactionEntity(
                                id = i.toLong(),
                                type = TransactionType.TRANSFER.name,
                                amount = 100_000L + i,
                                categoryId = null,
                                pocketId = bankId,
                                toPocketId = 1L,
                                note = "Chuyển #$i",
                                occurredAt = now - i * 60_000L,
                                createdAt = now,
                                updatedAt = now,
                            )
                        }

                        i % 7 == 0 -> {
                            TransactionEntity(
                                id = i.toLong(),
                                type = TransactionType.INCOME.name,
                                amount = 500_000L + i,
                                categoryId = 11L,
                                pocketId = bankId,
                                toPocketId = null,
                                note = "Thu #$i",
                                occurredAt = now - i * 60_000L,
                                createdAt = now,
                                updatedAt = now,
                            )
                        }

                        else -> {
                            TransactionEntity(
                                id = i.toLong(),
                                type = TransactionType.EXPENSE.name,
                                amount = 25_000L + i,
                                categoryId = if (i % 3 == 0) null else 1L,
                                pocketId = 1L,
                                toPocketId = null,
                                note = "Chi #$i",
                                occurredAt = now - i * 60_000L,
                                createdAt = now,
                                updatedAt = now,
                            )
                        }
                    }
                }
            database.transactionDao().insertAll(txns)

            val expectedTxns = database.transactionDao().getAllOnce()
            val out = ByteArrayOutputStream()
            assertTrue(backupManager.exportToStream(out) is AppResult.Success)
            val jsonBytes = out.toByteArray()

            database.transactionDao().deleteAll()
            val prepared =
                (
                    backupManager.prepareRestoreFromStream(
                        ByteArrayInputStream(jsonBytes),
                    ) as AppResult.Success
                ).value
            assertEquals(2_500, prepared.summary.transactionCount)
            assertTrue(backupManager.executeRestore(prepared) is AppResult.Success)
            assertEquals(expectedTxns, database.transactionDao().getAllOnce())
        }

    @Test
    fun `encrypted backup round-trip succeeds and wrong password or tampered payload fails without losing data`() =
        runTest {
            val now = clock.nowMillis()
            database.transactionDao().insert(
                TransactionEntity(
                    id = 42L,
                    type = TransactionType.EXPENSE.name,
                    amount = 65_000L,
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "bí mật cà phê",
                    occurredAt = now,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            val originalTxns = database.transactionDao().getAllOnce()

            val out = ByteArrayOutputStream()
            val exportRes = backupManager.exportToStream(out, password = "secret-password-123")
            assertTrue(exportRes is AppResult.Success)
            val encryptedJson = out.toString(Charsets.UTF_8.name())

            // Plaintext financial fields & password must never appear in encrypted envelope
            assertTrue(encryptedJson.contains(EncryptedBackupEnvelopeV1.ENCRYPTED_FORMAT))
            assertFalse(encryptedJson.contains("bí mật cà phê"))
            assertFalse(encryptedJson.contains("65000"))
            assertFalse(encryptedJson.contains("secret-password-123"))

            // Too short password rejected on export
            val shortOut = ByteArrayOutputStream()
            val shortRes = backupManager.exportToStream(shortOut, password = "123")
            assertEquals(AppResult.Failure(AppError.Backup(BackupError.PASSWORD_REQUIRED)), shortRes)

            // Inspecting encrypted stream prompts for password
            val inspectionRes = backupManager.inspectRestoreFromStream(ByteArrayInputStream(out.toByteArray()))
            assertTrue(inspectionRes is AppResult.Success)
            val needsPassword = (inspectionRes as AppResult.Success).value as RestoreInspection.NeedsPassword

            // Wrong password fails cleanly and preserves current DB
            val wrongRes = backupManager.decryptAndPrepareRestore(needsPassword.envelope, "wrong-pass")
            assertEquals(AppResult.Failure(AppError.Backup(BackupError.WRONG_PASSWORD)), wrongRes)
            assertEquals(originalTxns, database.transactionDao().getAllOnce())

            // Tampered ciphertext fails GCM authentication
            val tamperedEnvelope =
                needsPassword.envelope.copy(
                    ciphertextBase64 =
                        needsPassword.envelope.ciphertextBase64.dropLast(4) + "AAAA",
                )
            val tamperedRes = backupManager.decryptAndPrepareRestore(tamperedEnvelope, "secret-password-123")
            assertTrue(tamperedRes is AppResult.Failure)

            // Wipe DB then decrypt with correct password and restore
            database.transactionDao().deleteAll()
            val preparedRes = backupManager.decryptAndPrepareRestore(needsPassword.envelope, "secret-password-123")
            assertTrue(preparedRes is AppResult.Success)
            val prepared = (preparedRes as AppResult.Success).value
            assertEquals(1, prepared.summary.transactionCount)

            val restoreRes = backupManager.executeRestore(prepared)
            assertTrue(restoreRes is AppResult.Success)
            assertEquals(originalTxns, database.transactionDao().getAllOnce())
        }

    private fun assertBackupError(
        rawJson: String,
        expected: BackupError,
    ) {
        val result = backupManager.validateAndPrepareRestore(rawJson)
        assertTrue("Expected Failure($expected) but got $result", result is AppResult.Failure)
        assertEquals(AppError.Backup(expected), (result as AppResult.Failure).error)
    }
}

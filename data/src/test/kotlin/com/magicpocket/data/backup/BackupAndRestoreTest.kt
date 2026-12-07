package com.magicpocket.data.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.data.preferences.PreferencesDataStore
import com.magicpocket.data.testutil.DataTestClock
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.BackupError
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
                transactionDao = database.transactionDao(),
                preferencesRepository = prefsStore,
                safetyBackupStore = safetyStore,
                clock = clock,
                appVersion = "2.0.0",
                ioDispatcher = UnconfinedTestDispatcher(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `v2 round-trip preserves pockets transactions and v2 settings while keeping local lock intact`() =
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
                    TransactionEntity(1L, TransactionType.EXPENSE.name, 45_000L, 1L, "cơm", now, now, now),
                    TransactionEntity(2L, TransactionType.INCOME.name, 500_000L, bankId, "thưởng", now, now, now),
                    TransactionEntity(3L, TransactionType.ADJUSTMENT.name, -10_000L, 1L, "lệch", now, now, now),
                ),
            )

            prefsStore.update {
                it.copy(
                    unit = AmountUnit.D,
                    reminderEnabled = true,
                    reminderMinuteOfDay = 20 * 60,
                    soundOnSave = true,
                    hapticsEnabled = false,
                    hideAmountsInNotificationsWhenLocked = false,
                    lockEnabled = true,
                    lockTimeoutSec = 60,
                    pinHash = "secret-hash",
                    pinSalt = "secret-salt",
                    draft = EntryDraft("25", TransactionType.EXPENSE, 1L, "draft", now),
                )
            }

            val output = ByteArrayOutputStream()
            val exportRes = backupManager.exportToStream(output)
            assertTrue(exportRes is AppResult.Success)
            val exportedJson = output.toString(Charsets.UTF_8.name())

            assertTrue(exportedJson.contains("\"version\":2"))
            assertTrue(exportedJson.contains("\"schemaVersion\":2"))
            assertFalse(exportedJson.contains("secret-hash"))
            assertFalse(exportedJson.contains("secret-salt"))
            assertFalse(exportedJson.contains("lockEnabled"))
            assertFalse(exportedJson.contains("lockTimeoutSec"))
            assertFalse(exportedJson.contains("pinHash"))
            assertFalse(exportedJson.contains("pinSalt"))
            assertFalse(exportedJson.contains("draft"))
            assertFalse(exportedJson.contains("monthlyBudget"))
            assertFalse(exportedJson.contains("categories"))
            assertFalse(exportedJson.contains("dayMarks"))

            val expectedPockets = database.pocketDao().getAllOnce()
            val expectedTxns = database.transactionDao().getAllOnce()

            // Wipe/mutate DB and set different local PIN/lock settings on target device
            database.transactionDao().deleteAll()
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
            assertEquals(expectedTxns, database.transactionDao().getAllOnce())

            val restoredPrefs = prefsStore.getSnapshot()
            assertEquals(AmountUnit.D, restoredPrefs.unit)
            assertTrue(restoredPrefs.reminderEnabled)
            assertEquals(20 * 60, restoredPrefs.reminderMinuteOfDay)
            assertTrue(restoredPrefs.soundOnSave)
            assertFalse(restoredPrefs.hapticsEnabled)
            assertFalse(restoredPrefs.hideAmountsInNotificationsWhenLocked)
            // Local PIN & lock preserved
            assertTrue(restoredPrefs.lockEnabled)
            assertEquals(120, restoredPrefs.lockTimeoutSec)
            assertEquals("target-pin-hash", restoredPrefs.pinHash)
            assertEquals("target-pin-salt", restoredPrefs.pinSalt)
            assertNull(restoredPrefs.draft)
        }

    @Test
    fun `backward-compatible v1 backup restore converts transfers to adjustments and preserves balances`() =
        runTest {
            val now = clock.nowMillis()
            val v1Data =
                BackupDataV1(
                    pockets =
                        listOf(
                            BackupPocketDto(1L, "Tiền mặt", PocketKind.CASH.name, 1_000_000L, 0, false, now),
                            BackupPocketDto(2L, "Ngân hàng", PocketKind.BANK.name, 5_000_000L, 1, false, now),
                        ),
                    categories =
                        listOf(
                            BackupCategoryDto(1L, "Ăn uống", "restaurant", 0, "EXPENSE", 0, false, now),
                            BackupCategoryDto(11L, "Lương", "payments", 0, "INCOME", 0, false, now),
                        ),
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "EXPENSE", 100_000L, 1L, 1L, null, "bún chả", now, now, now),
                            BackupTransactionDto(2L, "INCOME", 2_000_000L, 11L, 2L, null, "lương", now, now, now),
                            BackupTransactionDto(3L, "TRANSFER", 500_000L, null, 2L, 1L, "rút tiền", now, now, now),
                            BackupTransactionDto(4L, "ADJUSTMENT", -50_000L, null, 1L, null, "kiểm đếm", now, now, now),
                        ),
                    dayMarks = listOf(BackupDayMarkDto(20_528L, "NO_SPEND", now)),
                    settings =
                        BackupSettingsDto(
                            unit = AmountUnit.D.name,
                            monthlyBudget = 6_000_000L,
                            reminderEnabled = true,
                            reminderMinuteOfDay = 21 * 60,
                            recapEnabled = true,
                            recapMinuteOfDay = 20 * 60,
                            soundOnSave = true,
                            hapticsEnabled = false,
                            categorySuggestionEnabled = true,
                            hideAmountsInNotificationsWhenLocked = false,
                            budgetAlertEnabled = true,
                        ),
                )
            val v1Payload =
                BackupPayloadV1(
                    createdAt = now,
                    appVersion = "1.0.0",
                    checksum = BackupChecksum.computeDataChecksum(v1Data),
                    data = v1Data,
                )
            val v1Json = testJson.encodeToString(BackupPayloadV1.serializer(), v1Payload)

            val preparedRes = backupManager.validateAndPrepareRestore(v1Json)
            assertTrue("Expected Success, got $preparedRes", preparedRes is AppResult.Success)
            val prepared = (preparedRes as AppResult.Success).value
            assertEquals(5, prepared.summary.transactionCount)
            assertEquals(2, prepared.summary.pocketCount)

            val restoreRes = backupManager.executeRestore(prepared)
            assertTrue(restoreRes is AppResult.Success)

            // Cash: 1_000_000 - 100_000 + 500_000 (from transfer) - 50_000 (adj) = 1_350_000
            // Bank: 5_000_000 + 2_000_000 - 500_000 (from transfer) = 6_500_000
            assertEquals(1_350_000L, database.pocketDao().getBalanceById(1L))
            assertEquals(6_500_000L, database.pocketDao().getBalanceById(2L))

            val restoredTxns = database.transactionDao().getAllOnce()
            assertEquals(5, restoredTxns.size)
            assertTrue(restoredTxns.none { it.type == "TRANSFER" })
            assertEquals(3, restoredTxns.count { it.type == TransactionType.ADJUSTMENT.name })

            // Period totals exclude ADJUSTMENT
            val totals =
                database.transactionDao().getPeriodTotals(now - 1_000L, now + 1_000L).associate {
                    it.type to it.total
                }
            assertEquals(100_000L, totals[TransactionType.EXPENSE.name])
            assertEquals(2_000_000L, totals[TransactionType.INCOME.name])

            val restoredPrefs = prefsStore.getSnapshot()
            assertEquals(AmountUnit.D, restoredPrefs.unit)
            assertTrue(restoredPrefs.reminderEnabled)
            assertTrue(restoredPrefs.soundOnSave)
            assertFalse(restoredPrefs.hapticsEnabled)
            assertFalse(restoredPrefs.hideAmountsInNotificationsWhenLocked)
        }

    @Test
    fun `rejects corrupted json checksum mismatch unsupported version schema too new and invalid integrity`() =
        runTest {
            val validJson = (backupManager.createBackupJson() as AppResult.Success).value
            val validPayload = testJson.decodeFromString(BackupPayloadV2.serializer(), validJson)

            assertBackupError("{not-json", BackupError.INVALID_FORMAT)

            val wrongFormat = validJson.replace("\"magicpocket-backup\"", "\"other-app\"")
            assertBackupError(wrongFormat, BackupError.INVALID_FORMAT)

            val wrongVersion = validJson.replace("\"version\":2", "\"version\":9")
            assertBackupError(wrongVersion, BackupError.UNSUPPORTED_VERSION)

            val schemaTooNew = validJson.replace("\"schemaVersion\":2", "\"schemaVersion\":99")
            assertBackupError(schemaTooNew, BackupError.SCHEMA_TOO_NEW)

            val tamperedChecksum = validJson.replace("Tiền mặt", "Tiền giấy")
            assertBackupError(tamperedChecksum, BackupError.CHECKSUM_MISMATCH)

            // Re-sign helper for semantic validation failures
            fun resignV2(data: BackupDataV2): String {
                val payload =
                    validPayload.copy(
                        checksum = BackupChecksum.computeDataChecksum(data),
                        data = data,
                    )
                return testJson.encodeToString(BackupPayloadV2.serializer(), payload)
            }

            // Broken FK pocketId
            val brokenFk =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDtoV2(1L, "EXPENSE", 25_000L, 999L, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resignV2(brokenFk), BackupError.BROKEN_REFERENCE)

            // Zero active pockets
            val noActivePockets =
                validPayload.data.copy(
                    pockets = validPayload.data.pockets.map { it.copy(isArchived = true) },
                )
            assertBackupError(resignV2(noActivePockets), BackupError.BROKEN_REFERENCE)

            // Invalid amount 0 for EXPENSE and ADJUSTMENT
            val zeroExpense =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDtoV2(1L, "EXPENSE", 0L, 1L, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resignV2(zeroExpense), BackupError.INVALID_FORMAT)

            val zeroAdj =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDtoV2(1L, "ADJUSTMENT", 0L, 1L, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resignV2(zeroAdj), BackupError.INVALID_FORMAT)

            // Note > 200 chars
            val longNote =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDtoV2(
                                1L,
                                "EXPENSE",
                                10_000L,
                                1L,
                                "x".repeat(201),
                                1000L,
                                1000L,
                                1000L,
                            ),
                        ),
                )
            assertBackupError(resignV2(longNote), BackupError.INVALID_FORMAT)

            // Legacy TRANSFER is rejected inside v2 payload
            val transferInV2 =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDtoV2(1L, "TRANSFER", 10_000L, 1L, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resignV2(transferInV2), BackupError.INVALID_FORMAT)

            // Long.MIN_VALUE adjustment amount must not overflow abs()
            val minLongAdj =
                validPayload.data.copy(
                    transactions =
                        listOf(
                            BackupTransactionDtoV2(1L, "ADJUSTMENT", Long.MIN_VALUE, 1L, null, 1000L, 1000L, 1000L),
                        ),
                )
            assertBackupError(resignV2(minLongAdj), BackupError.INVALID_FORMAT)

            // v1 semantic check: same-pocket transfer rejected
            val v1BadData =
                BackupDataV1(
                    pockets = listOf(BackupPocketDto(1L, "Tiền mặt", PocketKind.CASH.name, 0L, 0, false, 1000L)),
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "TRANSFER", 10_000L, null, 1L, 1L, null, 1000L, 1000L, 1000L),
                        ),
                )
            val v1BadPayload =
                BackupPayloadV1(
                    createdAt = 1000L,
                    appVersion = "1.0.0",
                    checksum = BackupChecksum.computeDataChecksum(v1BadData),
                    data = v1BadData,
                )
            assertBackupError(
                testJson.encodeToString(BackupPayloadV1.serializer(), v1BadPayload),
                BackupError.INVALID_FORMAT,
            )

            // Non-primitive JSON header fields
            assertBackupError("""{"format":{}}""", BackupError.INVALID_FORMAT)
            assertBackupError("""{"format":"magicpocket-backup","version":[]}""", BackupError.INVALID_FORMAT)
            assertBackupError(
                """{"format":"magicpocket-backup","version":2,"schemaVersion":"2"}""",
                BackupError.INVALID_FORMAT,
            )
            assertBackupError(
                """{"format":"magicpocket-backup","version":2,"schemaVersion":2,"checksum":123}""",
                BackupError.INVALID_FORMAT,
            )
            assertBackupError(
                """{"format":"magicpocket-backup","version":2,"schemaVersion":2,"checksum":"sha256:00","data":[]}""",
                BackupError.INVALID_FORMAT,
            )
        }

    @Test
    fun `mid-transaction failure rolls back preserving existing data and prunes old safety backups`() =
        runTest {
            val now = clock.nowMillis()
            database.transactionDao().insert(
                TransactionEntity(0L, TransactionType.EXPENSE.name, 75_000L, 1L, "dữ liệu gốc", now, now, now),
            )
            val originalPockets = database.pocketDao().getAllOnce()
            val originalTxns = database.transactionDao().getAllOnce()

            // Create an old (> 7 days) safety backup
            val oldBackupClock = DataTestClock(initialMillis = now - 8L * 86_400_000L)
            val oldStore = SafetyBackupStore(filesDir, oldBackupClock)
            val oldFile = oldStore.writePreRestoreBackup("{}")
            assertTrue(oldFile.exists())

            // Construct a PreparedRestore whose transaction violates SQLite FK constraint at insert time
            val validJson = (backupManager.createBackupJson() as AppResult.Success).value
            val basePayload = testJson.decodeFromString(BackupPayloadV2.serializer(), validJson)
            val prepared =
                PreparedRestore(
                    summary = RestoreSummary(now, "2.0.0", 1, 1),
                    pockets = basePayload.data.pockets,
                    transactions =
                        listOf(
                            BackupTransactionDtoV2(
                                id = 10L,
                                type = "EXPENSE",
                                amount = 10_000L,
                                pocketId = 9999L,
                                note = "broken",
                                occurredAt = now,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        ),
                    settings = basePayload.data.settings,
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
    fun `stress test 2500 transactions v2 round-trip and checksum verification`() =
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
                                type = TransactionType.ADJUSTMENT.name,
                                amount = if (i % 20 == 0) -(100_000L + i) else 100_000L + i,
                                pocketId = bankId,
                                note = "Điều chỉnh #$i",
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
                                pocketId = bankId,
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
                                pocketId = 1L,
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
                    pocketId = 1L,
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

    @Test
    fun `encrypted v1 backup decrypts converts transfers to adjustments and restores cleanly`() =
        runTest {
            val now = clock.nowMillis()
            val v1Data =
                BackupDataV1(
                    pockets =
                        listOf(
                            BackupPocketDto(1L, "Tiền mặt", PocketKind.CASH.name, 500_000L, 0, false, now),
                            BackupPocketDto(2L, "Ngân hàng", PocketKind.BANK.name, 2_000_000L, 1, false, now),
                        ),
                    categories = listOf(BackupCategoryDto(1L, "Ăn", "restaurant", 0, "EXPENSE", 0, false, now)),
                    transactions =
                        listOf(
                            BackupTransactionDto(1L, "EXPENSE", 50_000L, 1L, 1L, null, "phở", now, now, now),
                            BackupTransactionDto(2L, "TRANSFER", 300_000L, null, 2L, 1L, "rút", now, now, now),
                        ),
                    dayMarks = listOf(BackupDayMarkDto(20_528L, "NO_SPEND", now)),
                    settings = BackupSettingsDto(unit = AmountUnit.K.name, monthlyBudget = 3_000_000L),
                )
            val v1Payload =
                BackupPayloadV1(
                    createdAt = now,
                    appVersion = "1.0.0",
                    checksum = BackupChecksum.computeDataChecksum(v1Data),
                    data = v1Data,
                )
            val v1Json = testJson.encodeToString(BackupPayloadV1.serializer(), v1Payload)
            val encResult = BackupCrypto.encrypt(v1Json, "v1-pass-secret") as AppResult.Success
            val encJson = testJson.encodeToString(EncryptedBackupEnvelopeV1.serializer(), encResult.value)

            val inspect =
                backupManager.inspectRestoreFromStream(
                    ByteArrayInputStream(encJson.toByteArray(Charsets.UTF_8)),
                ) as AppResult.Success
            val needsPw = inspect.value as RestoreInspection.NeedsPassword

            val prepared =
                (backupManager.decryptAndPrepareRestore(needsPw.envelope, "v1-pass-secret") as AppResult.Success).value
            assertEquals(3, prepared.summary.transactionCount)
            assertEquals(
                3,
                prepared.transactions
                    .map { it.id }
                    .distinct()
                    .size,
            )

            assertTrue(backupManager.executeRestore(prepared) is AppResult.Success)
            // Cash: 500_000 - 50_000 + 300_000 = 750_000; Bank: 2_000_000 - 300_000 = 1_700_000
            assertEquals(750_000L, database.pocketDao().getBalanceById(1L))
            assertEquals(1_700_000L, database.pocketDao().getBalanceById(2L))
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

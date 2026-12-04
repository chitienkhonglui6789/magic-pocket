package com.magicpocket.app.feature.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.magicpocket.app.R
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.AppTestFixtures
import com.magicpocket.app.testutil.FakeAppCategoryRepository
import com.magicpocket.app.testutil.FakeAppErrorLogRepository
import com.magicpocket.app.testutil.FakeAppLockController
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.app.testutil.FakeReminderSchedulerHook
import com.magicpocket.app.testutil.FakeShortcutRefreshHook
import com.magicpocket.app.testutil.FakeWidgetRefreshHook
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.data.backup.BackupManager
import com.magicpocket.data.backup.CsvExporter
import com.magicpocket.data.backup.SafetyBackupStore
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.data.security.PinHasher
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.ReminderState
import com.magicpocket.domain.model.ReminderStatus
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.usecase.RefreshCategorySortOrder
import com.magicpocket.domain.usecase.SyncBudgetAlertState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempDir = TemporaryFolder()

    private lateinit var clock: AppTestClock
    private lateinit var database: MagicPocketDatabase
    private lateinit var txnRepo: FakeAppTransactionRepository
    private lateinit var categoryRepo: FakeAppCategoryRepository
    private lateinit var prefsRepo: FakeAppPreferencesRepository
    private lateinit var errorLogRepo: FakeAppErrorLogRepository
    private lateinit var widgetHook: FakeWidgetRefreshHook
    private lateinit var shortcutHook: FakeShortcutRefreshHook
    private lateinit var reminderHook: FakeReminderSchedulerHook
    private lateinit var lockController: FakeAppLockController

    @Before
    fun setUp() {
        clock = AppTestClock()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = MagicPocketDatabase.createInMemory(context, clock)
        txnRepo = FakeAppTransactionRepository()
        categoryRepo = FakeAppCategoryRepository(txnRepo)
        prefsRepo = FakeAppPreferencesRepository()
        errorLogRepo = FakeAppErrorLogRepository()
        widgetHook = FakeWidgetRefreshHook()
        shortcutHook = FakeShortcutRefreshHook()
        reminderHook = FakeReminderSchedulerHook()
        lockController = FakeAppLockController()

        categoryRepo.seed(
            listOf(
                AppTestFixtures.foodCategory,
                AppTestFixtures.coffeeCategory,
                AppTestFixtures.salaryCategory,
            ),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun createViewModel(): SettingsViewModel {
        val io = UnconfinedTestDispatcher()
        val backupManager =
            BackupManager(
                database = database,
                pocketDao = database.pocketDao(),
                categoryDao = database.categoryDao(),
                transactionDao = database.transactionDao(),
                dayMarkDao = database.dayMarkDao(),
                preferencesRepository = prefsRepo,
                safetyBackupStore = SafetyBackupStore(tempDir.newFolder("safety"), clock),
                clock = clock,
                appVersion = "1.0.0",
                ioDispatcher = io,
            )
        val csvExporter =
            CsvExporter(
                transactionDao = database.transactionDao(),
                categoryDao = database.categoryDao(),
                pocketDao = database.pocketDao(),
                clock = clock,
                ioDispatcher = io,
            )
        return SettingsViewModel(
            appVersion = "1.0.0",
            preferencesRepository = prefsRepo,
            categoryRepository = categoryRepo,
            transactionRepository = txnRepo,
            appErrorLogRepository = errorLogRepo,
            syncBudgetAlertState = SyncBudgetAlertState(txnRepo, prefsRepo, clock),
            refreshCategorySortOrder = RefreshCategorySortOrder(categoryRepo, txnRepo, prefsRepo, clock),
            backupManager = backupManager,
            csvExporter = csvExporter,
            widgetRefreshHook = widgetHook,
            shortcutRefreshHook = shortcutHook,
            reminderSchedulerHook = reminderHook,
            appLockController = lockController,
            clock = clock,
            ioDispatcher = io,
        )
    }

    @Test
    fun `updates preference toggles and reminder or recap schedules`() =
        runTest {
            prefsRepo.update {
                AppPreferences(
                    reminderState = ReminderState(status = ReminderStatus.STOPPED, consecutiveIgnored = 7),
                    reminderStoppedNoticePending = true,
                    recapAutoStopped = true,
                    recapIgnoredCount = 3,
                    recapStoppedNoticePending = true,
                )
            }
            val vm = createViewModel()
            runCurrent()

            vm.onEvent(SettingsEvent.SetUnit(AmountUnit.D))
            vm.onEvent(SettingsEvent.SetHapticsEnabled(false))
            vm.onEvent(SettingsEvent.SetSoundOnSave(true))
            vm.onEvent(SettingsEvent.SetCategorySuggestionEnabled(false))
            vm.onEvent(SettingsEvent.SetReminderEnabled(true))
            vm.onEvent(SettingsEvent.SetReminderTime(20 * 60 + 30))
            vm.onEvent(SettingsEvent.SetRecapEnabled(true))
            runCurrent()

            val prefs = prefsRepo.getSnapshot()
            assertEquals(AmountUnit.D, prefs.unit)
            assertFalse(prefs.hapticsEnabled)
            assertTrue(prefs.soundOnSave)
            assertFalse(prefs.categorySuggestionEnabled)
            assertTrue(prefs.reminderEnabled)
            assertEquals(ReminderStatus.ACTIVE, prefs.reminderState.status)
            assertEquals(0, prefs.reminderState.consecutiveIgnored)
            assertFalse(prefs.reminderStoppedNoticePending)
            assertEquals(20 * 60 + 30, prefs.reminderMinuteOfDay)
            assertTrue(prefs.recapEnabled)
            assertFalse(prefs.recapAutoStopped)
            assertEquals(0, prefs.recapIgnoredCount)
            assertEquals(3, reminderHook.rescheduleCount)
        }

    @Test
    fun `savePin hashes with PinHasher verifies old pin on change and rejects wrong old pin`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            // Initial PIN setup
            vm.effects.test {
                vm.onEvent(SettingsEvent.SavePin(oldPin = null, newPin = "1234", enableLock = true))
                runCurrent()
                assertEquals(SettingsEffect.PinSaved, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            val afterSetup = prefsRepo.getSnapshot()
            assertTrue(afterSetup.lockEnabled)
            assertNotNull(afterSetup.pinHash)
            assertNotNull(afterSetup.pinSalt)
            assertTrue(PinHasher.verifyPin("1234", afterSetup.pinHash!!, afterSetup.pinSalt!!))

            // Wrong old PIN fails
            vm.effects.test {
                vm.onEvent(SettingsEvent.SavePin(oldPin = "0000", newPin = "5678", enableLock = true))
                runCurrent()
                assertEquals(SettingsEffect.PinSaveFailedWrongOld, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertTrue(
                PinHasher.verifyPin("1234", prefsRepo.getSnapshot().pinHash!!, prefsRepo.getSnapshot().pinSalt!!),
            )

            // Correct old PIN updates hash
            vm.effects.test {
                vm.onEvent(SettingsEvent.SavePin(oldPin = "1234", newPin = "5678", enableLock = false))
                runCurrent()
                assertEquals(SettingsEffect.PinSaved, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertTrue(
                PinHasher.verifyPin("5678", prefsRepo.getSnapshot().pinHash!!, prefsRepo.getSnapshot().pinSalt!!),
            )
        }

    @Test
    fun `category hide reorder replace-delete and merge update repositories and shortcuts`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    Transaction(1L, TransactionType.EXPENSE, Money(30_000L), 2L, 1L, null, "cf", now, now, now),
                ),
            )
            val vm = createViewModel()
            runCurrent()

            // Hide category 2
            vm.onEvent(SettingsEvent.ToggleCategoryHidden(AppTestFixtures.coffeeCategory))
            runCurrent()
            assertTrue(categoryRepo.getById(2L)?.isHidden == true)

            // Move category 2 up -> marks chipOrderUserCustomized
            vm.onEvent(SettingsEvent.MoveCategory(categoryId = 2L, kind = CategoryKind.EXPENSE, moveUp = true))
            runCurrent()
            assertTrue(prefsRepo.getSnapshot().chipOrderUserCustomized)

            // Merge category 2 into category 1 -> reassigns txn #1 to category 1 and deletes category 2
            vm.onEvent(SettingsEvent.MergeCategory(sourceId = 2L, targetId = 1L))
            runCurrent()
            assertNull(categoryRepo.getById(2L))
            assertEquals(1L, txnRepo.getById(1L)?.categoryId)
            assertTrue(shortcutHook.refreshCount >= 3)
        }

    @Test
    fun `encrypted backup export and restore prompts for password handles wrong password and restores data`() =
        runTest {
            val now = clock.nowMillis()
            database.transactionDao().insert(
                TransactionEntity(
                    id = 77L,
                    type = TransactionType.EXPENSE.name,
                    amount = 88_000L,
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "test mã hóa",
                    occurredAt = now,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            val vm = createViewModel()
            runCurrent()

            val out = ByteArrayOutputStream()
            vm.exportBackupToStream(out, password = "my-strong-password")
            awaitUntil { !vm.uiState.value.isBackupBusy && out.size() > 0 }

            // Wipe DB and inspect encrypted restore file
            database.transactionDao().deleteAll()
            vm.prepareRestoreFromStream(ByteArrayInputStream(out.toByteArray()))
            awaitUntil { !vm.uiState.value.isBackupBusy && vm.uiState.value.pendingEncryptedRestore != null }

            assertNotNull(vm.uiState.value.pendingEncryptedRestore)
            assertNull(vm.uiState.value.pendingRestore)

            // Wrong password keeps dialog open and sets inline error
            vm.onEvent(SettingsEvent.SubmitEncryptedRestorePassword("wrong-password"))
            awaitUntil { !vm.uiState.value.isBackupBusy && vm.uiState.value.encryptedRestoreError != null }
            assertNotNull(vm.uiState.value.pendingEncryptedRestore)
            assertEquals(
                UiText.StringResource(R.string.backup_err_wrong_password),
                vm.uiState.value.encryptedRestoreError,
            )
            assertTrue(database.transactionDao().getAllOnce().isEmpty())

            // Correct password transitions to confirmation summary
            vm.onEvent(SettingsEvent.SubmitEncryptedRestorePassword("my-strong-password"))
            awaitUntil { !vm.uiState.value.isBackupBusy && vm.uiState.value.pendingRestore != null }
            assertNull(vm.uiState.value.pendingEncryptedRestore)
            assertNull(vm.uiState.value.encryptedRestoreError)
            assertNotNull(vm.uiState.value.pendingRestore)
            assertEquals(
                1,
                vm.uiState.value.pendingRestore!!
                    .summary.transactionCount,
            )

            // Confirm restore puts transaction back
            vm.onEvent(SettingsEvent.ConfirmPendingRestore)
            awaitUntil { !vm.uiState.value.isBackupBusy && vm.uiState.value.pendingRestore == null }
            assertNull(vm.uiState.value.pendingRestore)
            assertEquals(1, database.transactionDao().getAllOnce().size)
            assertEquals(
                88_000L,
                database
                    .transactionDao()
                    .getAllOnce()
                    .first()
                    .amount,
            )
        }

    @Test
    fun `disableLockWithPin validates PIN and setBudgetAlertEnabled updates preferences`() =
        runTest {
            val hashed = PinHasher.hashPin("1357")
            prefsRepo.update {
                it.copy(
                    lockEnabled = true,
                    pinHash = hashed.hashBase64,
                    pinSalt = hashed.saltBase64,
                    budgetAlertEnabled = true,
                )
            }
            val vm = createViewModel()
            runCurrent()

            vm.onEvent(SettingsEvent.SetBudgetAlertEnabled(false))
            runCurrent()
            assertFalse(prefsRepo.getSnapshot().budgetAlertEnabled)

            vm.effects.test {
                vm.onEvent(SettingsEvent.DisableLockWithPin("0000"))
                runCurrent()
                assertEquals(SettingsEffect.PinSaveFailedWrongOld, awaitItem())
                assertTrue(prefsRepo.getSnapshot().lockEnabled)

                vm.onEvent(SettingsEvent.DisableLockWithPin("1357"))
                runCurrent()
                assertEquals(SettingsEffect.LockDisabled, awaitItem())
                assertFalse(prefsRepo.getSnapshot().lockEnabled)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private suspend fun TestScope.awaitUntil(predicate: () -> Boolean) {
        repeat(100) {
            runCurrent()
            if (predicate()) return
            withContext(Dispatchers.Default) { delay(20) }
        }
    }
}

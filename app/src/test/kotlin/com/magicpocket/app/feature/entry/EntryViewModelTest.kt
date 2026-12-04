package com.magicpocket.app.feature.entry

import app.cash.turbine.test
import com.magicpocket.app.R
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.AppTestFixtures
import com.magicpocket.app.testutil.FakeAppCategoryRepository
import com.magicpocket.app.testutil.FakeAppDayMarkRepository
import com.magicpocket.app.testutil.FakeAppPocketRepository
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.app.testutil.FakeBudgetAlertNotifier
import com.magicpocket.app.testutil.FakeShortcutRefreshHook
import com.magicpocket.app.testutil.FakeWidgetRefreshHook
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.app.ui.components.LastSavedDisplay
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.logic.CategorySuggester
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.EntryDraft
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.KeypadToken
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.RestoreDeletedTransaction
import com.magicpocket.domain.usecase.ToggleNoSpendDay
import com.magicpocket.domain.usecase.UpdateTransaction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class EntryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var clock: AppTestClock
    private lateinit var txnRepo: FakeAppTransactionRepository
    private lateinit var pocketRepo: FakeAppPocketRepository
    private lateinit var categoryRepo: FakeAppCategoryRepository
    private lateinit var dayMarkRepo: FakeAppDayMarkRepository
    private lateinit var prefsRepo: FakeAppPreferencesRepository
    private lateinit var widgetHook: FakeWidgetRefreshHook
    private lateinit var shortcutHook: FakeShortcutRefreshHook
    private lateinit var budgetNotifier: FakeBudgetAlertNotifier

    @Before
    fun setUp() {
        clock = AppTestClock()
        txnRepo = FakeAppTransactionRepository()
        pocketRepo = FakeAppPocketRepository(txnRepo)
        categoryRepo = FakeAppCategoryRepository(txnRepo)
        dayMarkRepo = FakeAppDayMarkRepository()
        prefsRepo = FakeAppPreferencesRepository()
        widgetHook = FakeWidgetRefreshHook()
        shortcutHook = FakeShortcutRefreshHook()
        budgetNotifier = FakeBudgetAlertNotifier()

        pocketRepo.seed(listOf(AppTestFixtures.cashPocket, AppTestFixtures.bankPocket))
        categoryRepo.seed(
            listOf(
                AppTestFixtures.foodCategory,
                AppTestFixtures.coffeeCategory,
                AppTestFixtures.salaryCategory,
            ),
        )
    }

    private fun createViewModel(
        args: EntryRouteArgs = EntryRouteArgs(),
        lockedMode: Boolean = false,
        transactionRepo: TransactionRepository = txnRepo,
        preferencesRepo: PreferencesRepository = prefsRepo,
        widgetRefresh: WidgetRefreshHook = widgetHook,
        shortcutRefresh: ShortcutRefreshHook = shortcutHook,
    ): EntryViewModel {
        val addTxn = AddTransaction(transactionRepo, pocketRepo, categoryRepo, preferencesRepo, clock)
        val updateTxn = UpdateTransaction(transactionRepo, pocketRepo, categoryRepo, preferencesRepo, clock)
        val deleteTxn = DeleteTransaction(transactionRepo, preferencesRepo, clock)
        val restoreTxn = RestoreDeletedTransaction(transactionRepo, preferencesRepo, clock)
        val toggleNoSpend = ToggleNoSpendDay(dayMarkRepo, preferencesRepo, clock)
        return EntryViewModel(
            args = args,
            isQuickAddLockedMode = lockedMode,
            addTransaction = addTxn,
            updateTransaction = updateTxn,
            deleteTransaction = deleteTxn,
            restoreDeletedTransaction = restoreTxn,
            toggleNoSpendDay = toggleNoSpend,
            pocketRepository = pocketRepo,
            categoryRepository = categoryRepo,
            transactionRepository = transactionRepo,
            dayMarkRepository = dayMarkRepo,
            preferencesRepository = preferencesRepo,
            categorySuggester = CategorySuggester(),
            widgetRefreshHook = widgetRefresh,
            shortcutRefreshHook = shortcutRefresh,
            budgetAlertNotifier = budgetNotifier,
            clock = clock,
        )
    }

    @Test
    fun `fast capture loop saves transaction preserves date and pocket and supports undo`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            vm.onEvent(EntryEvent.SelectPocket(2L))
            vm.onEvent(EntryEvent.SelectCategory(2L))
            vm.onEvent(EntryEvent.UpdateNote("Cà phê sáng"))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))

            assertTrue(vm.uiState.value.canSave)

            vm.effects.test {
                vm.onEvent(EntryEvent.Save(saveAndContinue = true))
                runCurrent()

                val feedback = awaitItem()
                assertTrue(feedback is EntryEffect.PlaySaveFeedback)
                cancelAndIgnoreRemainingEvents()
            }

            assertEquals(1, txnRepo.countAll())
            val saved = txnRepo.snapshot().first()
            assertEquals(Money(25_000L), saved.amount)
            assertEquals(2L, saved.categoryId)
            assertEquals(2L, saved.pocketId)
            assertEquals("Cà phê sáng", saved.note)
            assertEquals(1, widgetHook.refreshCount)
            assertEquals(1, shortcutHook.refreshCount)

            // Save & Continue resets expression/category/note while preserving pocket & showing LastSavedLine
            val afterSave = vm.uiState.value
            assertEquals("", afterSave.expression)
            assertEquals(AmountParseResult.Empty, afterSave.parseResult)
            assertNull(afterSave.selectedCategoryId)
            assertEquals("", afterSave.note)
            assertEquals(2L, afterSave.selectedPocketId)
            assertTrue(afterSave.lastSavedDisplay is LastSavedDisplay.TransactionSaved)
            assertTrue(afterSave.postSaveSubline != null)

            // Undo last saved transaction deletes it
            vm.onEvent(EntryEvent.UndoLastTransaction(saved))
            runCurrent()
            assertEquals(0, txnRepo.countAll())
            assertEquals(LastSavedDisplay.EmptyToday, vm.uiState.value.lastSavedDisplay)
            assertNull(vm.uiState.value.postSaveSubline)

            // Backdated entry preserves selectedDate & selectedPocketId across Save & Continue
            val yesterday = LocalDate.of(2026, 3, 17)
            vm.onEvent(EntryEvent.SelectDate(yesterday))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D3))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            vm.onEvent(EntryEvent.Save(saveAndContinue = true))
            runCurrent()
            assertEquals(1, txnRepo.countAll())
            assertEquals(yesterday, vm.uiState.value.selectedDate)
            assertEquals(2L, vm.uiState.value.selectedPocketId)
        }

    @Test
    fun `markNoSpend toggles today dayMark and refreshes widget`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            vm.onEvent(EntryEvent.MarkNoSpend)
            runCurrent()

            assertEquals(LastSavedDisplay.NoSpendToday, vm.uiState.value.lastSavedDisplay)
            assertEquals(1, widgetHook.refreshCount)

            vm.onEvent(EntryEvent.UndoNoSpend)
            runCurrent()

            assertEquals(LastSavedDisplay.EmptyToday, vm.uiState.value.lastSavedDisplay)
            assertEquals(2, widgetHook.refreshCount)
        }

    @Test
    fun `draft restores within 10 minutes and expires after 10 minutes`() =
        runTest {
            val now = clock.nowMillis()
            prefsRepo.update {
                AppPreferences(
                    draft =
                        EntryDraft(
                            expression = "45",
                            tab = TransactionType.EXPENSE,
                            categoryId = 1L,
                            pocketId = 2L,
                            toPocketId = null,
                            note = "bún bò",
                            savedAtMillis = now - 5L * 60_000L,
                        ),
                )
            }

            val vm = createViewModel()
            vm.effects.test {
                runCurrent()
                val msg = awaitItem()
                assertTrue(msg is EntryEffect.ShowMessage)
                assertEquals(
                    R.string.draft_restored_notice,
                    ((msg as EntryEffect.ShowMessage).message as UiText.StringResource).resId,
                )
                cancelAndIgnoreRemainingEvents()
            }

            assertEquals("45", vm.uiState.value.expression)
            assertEquals(1L, vm.uiState.value.selectedCategoryId)
            assertEquals(2L, vm.uiState.value.selectedPocketId)
            assertEquals("bún bò", vm.uiState.value.note)

            // Expired draft (11 minutes old) must NOT restore
            prefsRepo.update {
                it.copy(
                    draft =
                        EntryDraft(
                            expression = "99",
                            tab = TransactionType.EXPENSE,
                            categoryId = 2L,
                            pocketId = 1L,
                            toPocketId = null,
                            note = "expired",
                            savedAtMillis = now - 11L * 60_000L,
                        ),
                )
            }
            val expiredVm = createViewModel()
            runCurrent()
            assertEquals("", expiredVm.uiState.value.expression)
            assertEquals("", expiredVm.uiState.value.note)
        }

    @Test
    fun `draft never overrides edit repeat deeplink or calendar prefill`() =
        runTest {
            val now = clock.nowMillis()
            val existing =
                Transaction(
                    id = 10L,
                    type = TransactionType.EXPENSE,
                    amount = Money(60_000L),
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "cơm tấm",
                    occurredAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            txnRepo.seed(listOf(existing))
            prefsRepo.update {
                AppPreferences(
                    draft =
                        EntryDraft(
                            expression = "999",
                            tab = TransactionType.INCOME,
                            categoryId = 11L,
                            pocketId = 2L,
                            toPocketId = null,
                            note = "stale draft",
                            savedAtMillis = now - 60_000L,
                        ),
                )
            }

            // 1) Edit mode
            val editVm = createViewModel(EntryRouteArgs(editTransactionId = 10L))
            runCurrent()
            assertTrue(editVm.uiState.value.isEditMode)
            assertEquals("60", editVm.uiState.value.expression)
            assertEquals("cơm tấm", editVm.uiState.value.note)

            // 2) Repeat mode
            val repeatVm = createViewModel(EntryRouteArgs(repeatTransactionId = 10L))
            runCurrent()
            assertFalse(repeatVm.uiState.value.isEditMode)
            assertEquals("60", repeatVm.uiState.value.expression)
            assertEquals("cơm tấm", repeatVm.uiState.value.note)

            // 3) Deeplink prefill
            val deeplinkVm =
                createViewModel(
                    EntryRouteArgs(type = "expense", amountVnd = 35_000L, categoryId = 2L, note = "dl"),
                )
            runCurrent()
            assertEquals("35", deeplinkVm.uiState.value.expression)
            assertEquals(2L, deeplinkVm.uiState.value.selectedCategoryId)
            assertEquals("dl", deeplinkVm.uiState.value.note)

            // 4) Calendar date prefill
            val pickedDate = LocalDate.of(2026, 3, 12)
            val calendarVm = createViewModel(EntryRouteArgs(dateEpochDay = pickedDate.toEpochDay()))
            runCurrent()
            assertEquals(pickedDate, calendarVm.uiState.value.selectedDate)
            assertEquals("", calendarVm.uiState.value.expression)
        }

    @Test
    fun `quickAddLockedMode hides pre-lock entries and postSaveSubline while showing current session saves`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    Transaction(
                        id = 5L,
                        type = TransactionType.EXPENSE,
                        amount = Money(120_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "trước khi khóa",
                        occurredAtMillis = now - 60_000L,
                        createdAtMillis = now - 60_000L,
                        updatedAtMillis = now - 60_000L,
                    ),
                ),
            )
            dayMarkRepo.setNoSpend(LocalDate.of(2026, 3, 18).toEpochDay(), now)

            val vm = createViewModel(lockedMode = true)
            runCurrent()

            assertTrue(vm.uiState.value.isQuickAddLockedMode)
            assertEquals(LastSavedDisplay.EmptyToday, vm.uiState.value.lastSavedDisplay)

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D3))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            vm.onEvent(EntryEvent.Save(saveAndContinue = true))
            runCurrent()

            // Post-save subline stays hidden in locked mode, while current session save appears in LastSavedLine
            assertNull(vm.uiState.value.postSaveSubline)
            assertTrue(vm.uiState.value.lastSavedDisplay is LastSavedDisplay.TransactionSaved)
            val displayed = (vm.uiState.value.lastSavedDisplay as LastSavedDisplay.TransactionSaved).transaction
            assertEquals(Money(30_000L), displayed.amount)
        }

    @Test
    fun `quickAddLockedMode hides pre-lock NO_SPEND mark and confirms current session MarkNoSpend`() =
        runTest {
            val now = clock.nowMillis()
            val todayEpochDay = LocalDate.of(2026, 3, 18).toEpochDay()
            dayMarkRepo.setNoSpend(todayEpochDay, now - 60_000L)

            val vm = createViewModel(lockedMode = true)
            runCurrent()

            // Pre-lock NO_SPEND mark must NOT be revealed
            assertEquals(LastSavedDisplay.EmptyToday, vm.uiState.value.lastSavedDisplay)

            // User explicitly marks NO_SPEND in this locked session -> confirmed in UI
            vm.onEvent(EntryEvent.MarkNoSpend)
            runCurrent()
            assertEquals(LastSavedDisplay.NoSpendToday, vm.uiState.value.lastSavedDisplay)
        }

    @Test
    fun `midnight day rollover updates todayDate and selectedDate on user interaction`() =
        runTest {
            val vm = createViewModel()
            runCurrent()
            assertEquals(LocalDate.of(2026, 3, 18), vm.uiState.value.todayDate)
            assertEquals(LocalDate.of(2026, 3, 18), vm.uiState.value.selectedDate)

            // Advance past midnight to 2026-03-19 00:05
            clock.setLocalDateTime(2026, 3, 19, 0, 5)
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            runCurrent()

            assertEquals(LocalDate.of(2026, 3, 19), vm.uiState.value.todayDate)
            assertEquals(LocalDate.of(2026, 3, 19), vm.uiState.value.selectedDate)
        }

    @Test
    fun `draft TTL boundary restores at exact 10 minutes and rejects negative skew`() =
        runTest {
            val now = clock.nowMillis()
            // Exact 10 minutes (600_000ms) -> restores
            prefsRepo.update {
                AppPreferences(
                    draft =
                        EntryDraft(
                            expression = "75",
                            tab = TransactionType.EXPENSE,
                            categoryId = 1L,
                            pocketId = 1L,
                            toPocketId = null,
                            note = "vừa đúng 10p",
                            savedAtMillis = now - 10L * 60_000L,
                        ),
                )
            }
            val atBoundaryVm = createViewModel()
            runCurrent()
            assertEquals("75", atBoundaryVm.uiState.value.expression)

            // Future savedAtMillis (negative clock skew) -> rejected
            prefsRepo.update {
                it.copy(
                    draft =
                        EntryDraft(
                            expression = "88",
                            tab = TransactionType.EXPENSE,
                            categoryId = 1L,
                            pocketId = 1L,
                            toPocketId = null,
                            note = "future",
                            savedAtMillis = now + 60_000L,
                        ),
                )
            }
            val futureVm = createViewModel()
            runCurrent()
            assertEquals("", futureVm.uiState.value.expression)
        }

    @Test
    fun `toggleUnit sanitizes expression from K to D and debounced draft saves`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            // Build "1.5tr+25" in K mode
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D1))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.DOT))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.TR))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.PLUS))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            assertEquals("1.5tr+25", vm.uiState.value.expression)

            // Wait 450ms for debounced draft save
            advanceTimeBy(450L)
            runCurrent()
            assertEquals("1.5tr+25", prefsRepo.getSnapshot().draft?.expression)

            // Switch unit K -> D: sanitizes "1.5tr+25" -> "15+25"
            vm.onEvent(EntryEvent.ToggleUnit)
            runCurrent()
            assertEquals(AmountUnit.D, vm.uiState.value.unit)
            assertEquals("15+25", vm.uiState.value.expression)
            assertEquals(AmountUnit.D, prefsRepo.getSnapshot().unit)
        }

    @Test
    fun `rapid digit typing reuses suggestion and unusual caches without re-querying per keystroke`() =
        runTest {
            val now = clock.nowMillis()
            val seeded =
                (1L..25L).map { idx ->
                    Transaction(
                        id = idx,
                        type = TransactionType.EXPENSE,
                        amount = Money(30_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "cơm trưa",
                        occurredAtMillis = now - idx * 3_600_000L,
                        createdAtMillis = now - idx * 3_600_000L,
                        updatedAtMillis = now - idx * 3_600_000L,
                    )
                }
            txnRepo.seed(seeded)
            val countingRepo = CountingTransactionRepository(txnRepo)
            val vm = createViewModel(transactionRepo = countingRepo)
            runCurrent()

            assertEquals(1, countingRepo.countAllCalls)
            assertEquals(1, countingRepo.getPeriodTransactionsCalls)
            assertEquals(0, countingRepo.getRecentForCategoryCalls)

            vm.onEvent(EntryEvent.SelectCategory(1L))
            runCurrent()

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            runCurrent()
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            runCurrent()
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            runCurrent()
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.PLUS))
            runCurrent()
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D1))
            runCurrent()
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            runCurrent()

            assertEquals(1, countingRepo.countAllCalls)
            assertEquals(1, countingRepo.getPeriodTransactionsCalls)
            assertEquals(1, countingRepo.getRecentForCategoryCalls)
        }

    @Test
    fun `suggestion and unusual caches invalidate when transactions or categories change`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    Transaction(
                        id = 1L,
                        type = TransactionType.EXPENSE,
                        amount = Money(40_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "phở",
                        occurredAtMillis = now - 60_000L,
                        createdAtMillis = now - 60_000L,
                        updatedAtMillis = now - 60_000L,
                    ),
                ),
            )
            val countingRepo = CountingTransactionRepository(txnRepo)
            val vm = createViewModel(transactionRepo = countingRepo)
            runCurrent()

            vm.onEvent(EntryEvent.SelectCategory(1L))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            runCurrent()
            assertEquals(1, countingRepo.countAllCalls)
            assertEquals(1, countingRepo.getPeriodTransactionsCalls)
            assertEquals(1, countingRepo.getRecentForCategoryCalls)

            // External transaction insert (e.g. from another screen/undo) invalidates cache
            txnRepo.insert(
                Transaction(
                    id = 0L,
                    type = TransactionType.EXPENSE,
                    amount = Money(55_000L),
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "bún",
                    occurredAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                preserveId = false,
            )
            runCurrent()

            assertEquals(2, countingRepo.countAllCalls)
            assertEquals(2, countingRepo.getPeriodTransactionsCalls)
            assertEquals(2, countingRepo.getRecentForCategoryCalls)

            // External category rename/merge invalidates cache
            categoryRepo.update(AppTestFixtures.foodCategory.copy(name = "Ăn uống mới"))
            runCurrent()

            assertEquals(3, countingRepo.countAllCalls)
            assertEquals(3, countingRepo.getPeriodTransactionsCalls)
            assertEquals(3, countingRepo.getRecentForCategoryCalls)
        }

    @Test
    fun `async clearDraft does not overwrite a newer draft typed after save`() =
        runTest {
            val gatedPrefs = GatedClearDraftPreferencesRepository(prefsRepo)
            val vm = createViewModel(preferencesRepo = gatedPrefs)
            runCurrent()

            // Type first entry and let debounced draft save persist "10"
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D1))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            advanceTimeBy(450L)
            runCurrent()
            assertEquals("10", prefsRepo.getSnapshot().draft?.expression)

            // Save first entry; async clearDraft pauses before writing null
            vm.onEvent(EntryEvent.Save(saveAndContinue = true))
            runCurrent()
            gatedPrefs.clearDraftStarted.await()

            // Immediately type next entry and wait for its draft "75" to persist
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D7))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            advanceTimeBy(450L)
            runCurrent()
            assertEquals("75", prefsRepo.getSnapshot().draft?.expression)

            // Release the older clearDraft call -> must NOT wipe out "75"
            gatedPrefs.allowClearDraftToProceed.complete(Unit)
            runCurrent()
            assertEquals("75", prefsRepo.getSnapshot().draft?.expression)
        }

    @Test
    fun `save resets form and becomes ready immediately even when widget refresh is suspended`() =
        runTest {
            val suspendingWidgetHook = SuspendingWidgetRefreshHook()
            val vm = createViewModel(widgetRefresh = suspendingWidgetHook)
            runCurrent()

            vm.onEvent(EntryEvent.SelectCategory(1L))
            vm.onEvent(EntryEvent.UpdateNote("bánh mì"))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))

            vm.effects.test {
                vm.onEvent(EntryEvent.Save(saveAndContinue = true))
                runCurrent()

                val feedback = awaitItem()
                assertTrue(feedback is EntryEffect.PlaySaveFeedback)
                cancelAndIgnoreRemainingEvents()
            }

            // While widgetRefreshHook.refresh() is still suspended, form is already reset & ready
            assertFalse(suspendingWidgetHook.completed)
            assertFalse(vm.uiState.value.isSaving)
            assertEquals("", vm.uiState.value.expression)
            assertEquals(AmountParseResult.Empty, vm.uiState.value.parseResult)
            assertNull(vm.uiState.value.selectedCategoryId)
            assertEquals("", vm.uiState.value.note)

            // User can immediately start typing the next entry
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D9))
            assertEquals("9", vm.uiState.value.expression)
            assertTrue(vm.uiState.value.canSave)

            // Let widget refresh finish
            suspendingWidgetHook.allowFinish.complete(Unit)
            runCurrent()
            assertTrue(suspendingWidgetHook.completed)
            assertEquals(1, shortcutHook.refreshCount)
        }

    @Test
    fun `uncategorizedCount change invalidates suggestion and unusual caches`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    Transaction(
                        id = 1L,
                        type = TransactionType.EXPENSE,
                        amount = Money(25_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "cũ chưa phân loại",
                        occurredAtMillis = now - 86_400_000L,
                        createdAtMillis = now - 86_400_000L,
                        updatedAtMillis = now - 86_400_000L,
                    ),
                    Transaction(
                        id = 2L,
                        type = TransactionType.EXPENSE,
                        amount = Money(40_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "giao dịch mới nhất",
                        occurredAtMillis = now - 60_000L,
                        createdAtMillis = now - 60_000L,
                        updatedAtMillis = now - 60_000L,
                    ),
                ),
            )
            val countingRepo = CountingTransactionRepository(txnRepo)
            val vm = createViewModel(transactionRepo = countingRepo)
            runCurrent()

            vm.onEvent(EntryEvent.SelectCategory(1L))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            runCurrent()
            assertEquals(1, countingRepo.countAllCalls)
            assertEquals(1, countingRepo.getPeriodTransactionsCalls)
            assertEquals(1, countingRepo.getRecentForCategoryCalls)

            // Quick Categorize on an older transaction keeps latestTxn and pocket balances identical,
            // changing only uncategorizedCount -> must still invalidate caches.
            txnRepo.bulkAssignCategory(listOf(1L), 1L)
            runCurrent()

            assertEquals(2, countingRepo.countAllCalls)
            assertEquals(2, countingRepo.getPeriodTransactionsCalls)
            assertEquals(2, countingRepo.getRecentForCategoryCalls)
        }

    @Test
    fun `rapid double Save while isSaving is true does not submit a second transaction`() =
        runTest {
            val gatedRepo = GatedInsertTransactionRepository(txnRepo)
            val vm = createViewModel(transactionRepo = gatedRepo)
            runCurrent()

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))

            vm.onEvent(EntryEvent.Save(saveAndContinue = true))
            runCurrent()
            gatedRepo.insertStarted.await()

            assertTrue(vm.uiState.value.isSaving)
            assertEquals(1, gatedRepo.insertCalls)

            // Second Save event while first is still in-flight must be ignored
            vm.onEvent(EntryEvent.Save(saveAndContinue = true))
            runCurrent()
            assertEquals(1, gatedRepo.insertCalls)

            gatedRepo.allowInsert.complete(Unit)
            runCurrent()

            assertFalse(vm.uiState.value.isSaving)
            assertEquals(1, txnRepo.countAll())
        }

    @Test
    fun `cache invalidation during in-flight suggestion load prevents stale cache population`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    Transaction(
                        id = 1L,
                        type = TransactionType.EXPENSE,
                        amount = Money(30_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "ăn sáng",
                        occurredAtMillis = now - 60_000L,
                        createdAtMillis = now - 60_000L,
                        updatedAtMillis = now - 60_000L,
                    ),
                ),
            )
            val gatedRepo = GatedPeriodTransactionsRepository(txnRepo)
            val vm = createViewModel(transactionRepo = gatedRepo)
            runCurrent()
            gatedRepo.firstLoadStarted.await()
            assertEquals(1, gatedRepo.getPeriodTransactionsCalls)

            // Invalidate cache externally while first suggestion load is still suspended
            txnRepo.insert(
                Transaction(
                    id = 0L,
                    type = TransactionType.EXPENSE,
                    amount = Money(45_000L),
                    categoryId = 2L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "cà phê",
                    occurredAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
                preserveId = false,
            )
            runCurrent()

            // Release the stale in-flight load -> must NOT populate cache
            gatedRepo.allowFirstLoad.complete(Unit)
            runCurrent()

            // Typing a digit now must trigger a fresh load instead of reusing stale cache
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            runCurrent()
            assertEquals(2, gatedRepo.getPeriodTransactionsCalls)
        }

    @Test
    fun `quickAdd locked mode hides recentNotes and draft then reveals notes on unlock`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.insert(
                Transaction(
                    id = 0L,
                    type = TransactionType.EXPENSE,
                    amount = Money(45_000L),
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "Private salary note",
                    occurredAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
            )
            prefsRepo.update {
                it.copy(
                    draft =
                        EntryDraft(
                            expression = "99",
                            tab = TransactionType.EXPENSE,
                            categoryId = 1L,
                            pocketId = 1L,
                            toPocketId = null,
                            note = "Draft note",
                            savedAtMillis = now - 1_000L,
                        ),
                )
            }

            val vm = createViewModel(lockedMode = true)
            runCurrent()

            assertTrue(vm.uiState.value.isQuickAddLockedMode)
            assertTrue(
                vm.uiState.value.recentNotes
                    .isEmpty(),
            )
            assertEquals("", vm.uiState.value.expression)
            assertEquals("", vm.uiState.value.note)

            vm.setQuickAddLockedMode(false)
            runCurrent()

            assertFalse(vm.uiState.value.isQuickAddLockedMode)
            assertEquals(listOf("Private salary note"), vm.uiState.value.recentNotes)
        }

    @Test
    fun `swapTransferPockets swaps source and destination pocket ids`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            vm.onEvent(EntryEvent.SelectTab(TransactionType.TRANSFER))
            vm.onEvent(EntryEvent.SelectPocket(1L))
            vm.onEvent(EntryEvent.SelectToPocket(2L))
            assertEquals(1L, vm.uiState.value.selectedPocketId)
            assertEquals(2L, vm.uiState.value.selectedToPocketId)

            vm.onEvent(EntryEvent.SwapTransferPockets)
            assertEquals(2L, vm.uiState.value.selectedPocketId)
            assertEquals(1L, vm.uiState.value.selectedToPocketId)
        }

    @Test
    fun `concurrent typing while save is in flight preserves new input on completion`() =
        runTest {
            val gatedRepo = GatedInsertTransactionRepository(txnRepo)
            val vm = createViewModel(transactionRepo = gatedRepo)
            runCurrent()

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            vm.onEvent(EntryEvent.Save(saveAndContinue = true))
            runCurrent()

            assertTrue(gatedRepo.insertStarted.isCompleted)
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D3))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            assertEquals("30", vm.uiState.value.expression)

            gatedRepo.allowInsert.complete(Unit)
            runCurrent()

            assertEquals("30", vm.uiState.value.expression)
            assertEquals(1, txnRepo.snapshot().size)
        }

    private class CountingTransactionRepository(
        private val delegate: TransactionRepository,
    ) : TransactionRepository by delegate {
        var countAllCalls = 0
        var getPeriodTransactionsCalls = 0
        var getRecentForCategoryCalls = 0

        override suspend fun countAll(): Int {
            countAllCalls++
            return delegate.countAll()
        }

        override suspend fun getPeriodTransactions(
            startMillis: Long,
            endMillis: Long,
        ): List<Transaction> {
            getPeriodTransactionsCalls++
            return delegate.getPeriodTransactions(startMillis, endMillis)
        }

        override suspend fun getRecentForCategory(
            categoryId: Long,
            limit: Int,
        ): List<Transaction> {
            getRecentForCategoryCalls++
            return delegate.getRecentForCategory(categoryId, limit)
        }
    }

    private class GatedClearDraftPreferencesRepository(
        private val delegate: PreferencesRepository,
    ) : PreferencesRepository by delegate {
        val clearDraftStarted = CompletableDeferred<Unit>()
        val allowClearDraftToProceed = CompletableDeferred<Unit>()

        override suspend fun update(transform: (AppPreferences) -> AppPreferences): AppResult<AppPreferences> {
            val current = delegate.getSnapshot()
            val candidate = transform(current)
            if (current.draft != null && candidate.draft == null && !clearDraftStarted.isCompleted) {
                clearDraftStarted.complete(Unit)
                allowClearDraftToProceed.await()
            }
            return delegate.update(transform)
        }
    }

    private class SuspendingWidgetRefreshHook : WidgetRefreshHook {
        val allowFinish = CompletableDeferred<Unit>()
        var completed = false

        override suspend fun refresh() {
            allowFinish.await()
            completed = true
        }
    }

    private class GatedInsertTransactionRepository(
        private val delegate: TransactionRepository,
    ) : TransactionRepository by delegate {
        val insertStarted = CompletableDeferred<Unit>()
        val allowInsert = CompletableDeferred<Unit>()
        var insertCalls = 0

        override suspend fun insert(
            transaction: Transaction,
            preserveId: Boolean,
        ): AppResult<Transaction> {
            insertCalls++
            if (!insertStarted.isCompleted) {
                insertStarted.complete(Unit)
            }
            allowInsert.await()
            return delegate.insert(transaction, preserveId)
        }
    }

    private class GatedPeriodTransactionsRepository(
        private val delegate: TransactionRepository,
    ) : TransactionRepository by delegate {
        val firstLoadStarted = CompletableDeferred<Unit>()
        val allowFirstLoad = CompletableDeferred<Unit>()
        var getPeriodTransactionsCalls = 0

        override suspend fun getPeriodTransactions(
            startMillis: Long,
            endMillis: Long,
        ): List<Transaction> {
            getPeriodTransactionsCalls++
            if (getPeriodTransactionsCalls == 1) {
                firstLoadStarted.complete(Unit)
                withContext(NonCancellable) {
                    allowFirstLoad.await()
                }
            }
            return delegate.getPeriodTransactions(startMillis, endMillis)
        }
    }
}

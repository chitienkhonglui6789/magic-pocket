package com.magicpocket.app.feature.entry

import app.cash.turbine.test
import com.magicpocket.app.R
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.AppTestFixtures
import com.magicpocket.app.testutil.FakeAppPocketRepository
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.app.testutil.FakeShortcutRefreshHook
import com.magicpocket.app.testutil.FakeWidgetRefreshHook
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.app.ui.components.LastSavedDisplay
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.EntryDraft
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.KeypadToken
import com.magicpocket.domain.parser.MoneyFormatter
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.UpdateTransaction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
    private lateinit var prefsRepo: FakeAppPreferencesRepository
    private lateinit var widgetHook: FakeWidgetRefreshHook
    private lateinit var shortcutHook: FakeShortcutRefreshHook

    @Before
    fun setUp() {
        clock = AppTestClock()
        txnRepo = FakeAppTransactionRepository()
        pocketRepo = FakeAppPocketRepository(txnRepo)
        prefsRepo = FakeAppPreferencesRepository()
        widgetHook = FakeWidgetRefreshHook()
        shortcutHook = FakeShortcutRefreshHook()

        pocketRepo.seed(listOf(AppTestFixtures.cashPocket, AppTestFixtures.bankPocket))
    }

    private fun createViewModel(
        args: EntryRouteArgs = EntryRouteArgs(),
        lockedMode: Boolean = false,
        transactionRepo: TransactionRepository = txnRepo,
        preferencesRepo: PreferencesRepository = prefsRepo,
        widgetRefresh: WidgetRefreshHook = widgetHook,
        shortcutRefresh: ShortcutRefreshHook = shortcutHook,
    ): EntryViewModel {
        val addTxn = AddTransaction(transactionRepo, pocketRepo, preferencesRepo, clock)
        val updateTxn = UpdateTransaction(transactionRepo, pocketRepo, clock)
        val deleteTxn = DeleteTransaction(transactionRepo)
        return EntryViewModel(
            args = args,
            isQuickAddLockedMode = lockedMode,
            addTransaction = addTxn,
            updateTransaction = updateTxn,
            deleteTransaction = deleteTxn,
            pocketRepository = pocketRepo,
            transactionRepository = transactionRepo,
            preferencesRepository = preferencesRepo,
            widgetRefreshHook = widgetRefresh,
            shortcutRefreshHook = shortcutRefresh,
            clock = clock,
        )
    }

    @Test
    fun `neutral start requires sign before save supports before or after digits and clears sign properly`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            // Cold start is neutral
            assertNull(vm.uiState.value.selectedType)
            assertEquals("", vm.uiState.value.rawAmount)
            assertFalse(vm.uiState.value.canSave)

            // Typing "25" keeps selectedType == null and canSave == false
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            assertEquals("25", vm.uiState.value.rawAmount)
            assertEquals(AmountParseResult.Valid(Money(25_000L)), vm.uiState.value.parseResult)
            assertNull(vm.uiState.value.selectedType)
            assertFalse(vm.uiState.value.canSave)

            // Selecting EXPENSE after digits enables canSave and preserves "25"
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.SELECT_EXPENSE))
            assertEquals(TransactionType.EXPENSE, vm.uiState.value.selectedType)
            assertEquals("25", vm.uiState.value.rawAmount)
            assertTrue(vm.uiState.value.canSave)

            // Switching to INCOME immediately switches sign without losing digits
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.SELECT_INCOME))
            assertEquals(TransactionType.INCOME, vm.uiState.value.selectedType)
            assertEquals("25", vm.uiState.value.rawAmount)
            assertTrue(vm.uiState.value.canSave)

            // BACKSPACE deletes digits first, keeping selectedType until empty, then clears selectedType
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.BACKSPACE))
            assertEquals("2", vm.uiState.value.rawAmount)
            assertEquals(TransactionType.INCOME, vm.uiState.value.selectedType)

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.BACKSPACE))
            assertEquals("", vm.uiState.value.rawAmount)
            assertEquals(TransactionType.INCOME, vm.uiState.value.selectedType)
            assertFalse(vm.uiState.value.canSave)

            // BACKSPACE on empty rawAmount resets selectedType to neutral null
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.BACKSPACE))
            assertEquals("", vm.uiState.value.rawAmount)
            assertNull(vm.uiState.value.selectedType)

            // Selecting sign BEFORE digits enables Save once digits are entered
            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))
            assertEquals(TransactionType.EXPENSE, vm.uiState.value.selectedType)
            assertFalse(vm.uiState.value.canSave)
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D4))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            assertEquals("40", vm.uiState.value.rawAmount)
            assertTrue(vm.uiState.value.canSave)

            // CLEAR resets both rawAmount and selectedType to neutral
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.CLEAR))
            assertEquals("", vm.uiState.value.rawAmount)
            assertNull(vm.uiState.value.selectedType)
            assertFalse(vm.uiState.value.canSave)
        }

    @Test
    fun `fast capture loop saves resets to neutral preserves date and pocket and supports undo`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            vm.onEvent(EntryEvent.SelectPocket(2L))
            vm.onEvent(EntryEvent.UpdateNote("Cà phê sáng"))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))
            assertTrue(vm.uiState.value.canSave)

            vm.effects.test {
                vm.onEvent(EntryEvent.Save)
                runCurrent()

                val feedback = awaitItem()
                assertTrue(feedback is EntryEffect.PlaySaveFeedback)
                cancelAndIgnoreRemainingEvents()
            }

            assertEquals(1, txnRepo.countAll())
            val saved = txnRepo.snapshot().first()
            assertEquals(TransactionType.EXPENSE, saved.type)
            assertEquals(Money(25_000L), saved.amount)
            assertEquals(2L, saved.pocketId)
            assertEquals("Cà phê sáng", saved.note)
            assertEquals(1, widgetHook.refreshCount)
            assertEquals(1, shortcutHook.refreshCount)

            // Save resets rawAmount, note, AND selectedType to neutral while preserving pocket & date
            val afterSave = vm.uiState.value
            assertEquals("", afterSave.rawAmount)
            assertNull(afterSave.selectedType)
            assertFalse(afterSave.canSave)
            assertEquals(AmountParseResult.Empty, afterSave.parseResult)
            assertEquals("", afterSave.note)
            assertEquals(2L, afterSave.selectedPocketId)
            assertTrue(afterSave.lastSavedDisplay is LastSavedDisplay.TransactionSaved)
            assertEquals(
                UiText.StringResource(
                    R.string.entry_subline_saved_format,
                    "−" + MoneyFormatter.formatFull(Money(25_000L)),
                ),
                afterSave.postSaveSubline,
            )

            // Undo last saved transaction deletes it
            vm.onEvent(EntryEvent.UndoLastTransaction(saved))
            runCurrent()
            assertEquals(0, txnRepo.countAll())
            assertEquals(LastSavedDisplay.EmptyToday, vm.uiState.value.lastSavedDisplay)
            assertNull(vm.uiState.value.postSaveSubline)

            // Backdated entry preserves selectedDate & selectedPocketId across Save
            val yesterday = LocalDate.of(2026, 3, 17)
            vm.onEvent(EntryEvent.SelectDate(yesterday))
            vm.onEvent(EntryEvent.SelectType(TransactionType.INCOME))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D3))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            vm.onEvent(EntryEvent.Save)
            runCurrent()
            assertEquals(1, txnRepo.countAll())
            val secondSaved = txnRepo.snapshot().first()
            assertEquals(TransactionType.INCOME, secondSaved.type)
            assertEquals(Money(30_000L), secondSaved.amount)
            assertEquals(yesterday, vm.uiState.value.selectedDate)
            assertEquals(2L, vm.uiState.value.selectedPocketId)
            assertNull(vm.uiState.value.selectedType)
        }

    @Test
    fun `expressionFromVnd in K mode formats millions cleanly without scientific notation`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    AppTestFixtures.txn(id = 1L, amountVnd = 1_000_000L, occurredAtMillis = now),
                    AppTestFixtures.txn(id = 2L, amountVnd = 1_500_000L, occurredAtMillis = now),
                    AppTestFixtures.txn(id = 3L, amountVnd = 1_000_000_000L, occurredAtMillis = now),
                    AppTestFixtures.txn(id = 4L, amountVnd = 500L, occurredAtMillis = now),
                ),
            )

            val vmMillion = createViewModel(EntryRouteArgs(editTransactionId = 1L))
            runCurrent()
            assertEquals("1000", vmMillion.uiState.value.rawAmount)
            assertFalse(
                vmMillion.uiState.value.rawAmount
                    .contains("E", ignoreCase = true),
            )
            assertEquals(AmountParseResult.Valid(Money(1_000_000L)), vmMillion.uiState.value.parseResult)

            val vmOneHalf = createViewModel(EntryRouteArgs(repeatTransactionId = 2L))
            runCurrent()
            assertEquals("1500", vmOneHalf.uiState.value.rawAmount)

            val vmBillion = createViewModel(EntryRouteArgs(editTransactionId = 3L))
            runCurrent()
            assertEquals("1000000", vmBillion.uiState.value.rawAmount)
            assertFalse(
                vmBillion.uiState.value.rawAmount
                    .contains("E", ignoreCase = true),
            )

            val vmHalfK = createViewModel(EntryRouteArgs(editTransactionId = 4L))
            runCurrent()
            assertEquals("0.5", vmHalfK.uiState.value.rawAmount)
        }

    @Test
    fun `edit and repeat flows load prefill update existing transaction and guard adjustment edits`() =
        runTest {
            val now = clock.nowMillis()
            val existing =
                AppTestFixtures.txn(
                    id = 10L,
                    type = TransactionType.EXPENSE,
                    amountVnd = 60_000L,
                    pocketId = 1L,
                    note = "cơm tấm",
                    occurredAtMillis = now,
                )
            val adjustment =
                AppTestFixtures.txn(
                    id = 11L,
                    type = TransactionType.ADJUSTMENT,
                    amountVnd = 100_000L,
                    pocketId = 1L,
                    note = "kiểm đếm",
                    occurredAtMillis = now,
                )
            txnRepo.seed(listOf(existing, adjustment))

            // 1) Edit mode updates existing transaction and emits NavigateBackAfterEdit
            val editVm = createViewModel(EntryRouteArgs(editTransactionId = 10L))
            runCurrent()
            assertTrue(editVm.uiState.value.isEditMode)
            assertEquals(TransactionType.EXPENSE, editVm.uiState.value.selectedType)
            assertEquals("60", editVm.uiState.value.rawAmount)
            assertEquals("cơm tấm", editVm.uiState.value.note)

            editVm.onEvent(EntryEvent.SelectType(TransactionType.INCOME))
            editVm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.CLEAR))
            editVm.onEvent(EntryEvent.SelectType(TransactionType.INCOME))
            editVm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D7))
            editVm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            editVm.onEvent(EntryEvent.UpdateNote("hoàn tiền"))

            editVm.effects.test {
                editVm.onEvent(EntryEvent.Save)
                runCurrent()
                assertTrue(awaitItem() is EntryEffect.PlaySaveFeedback)
                assertEquals(EntryEffect.NavigateBackAfterEdit, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            val updated = txnRepo.getById(10L)!!
            assertEquals(TransactionType.INCOME, updated.type)
            assertEquals(Money(75_000L), updated.amount)
            assertEquals("hoàn tiền", updated.note)

            // 2) Editing ADJUSTMENT is rejected and navigates back
            val adjVm = createViewModel(EntryRouteArgs(editTransactionId = 11L))
            adjVm.effects.test {
                runCurrent()
                val msg = awaitItem() as EntryEffect.ShowMessage
                assertEquals(
                    UiText.StringResource(R.string.error_cannot_edit_adjustment),
                    msg.message,
                )
                assertEquals(EntryEffect.NavigateBackAfterEdit, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            // 3) Repeat mode clones transaction with today's date and non-edit mode
            val repeatVm = createViewModel(EntryRouteArgs(repeatTransactionId = 10L))
            runCurrent()
            assertFalse(repeatVm.uiState.value.isEditMode)
            assertEquals(TransactionType.INCOME, repeatVm.uiState.value.selectedType)
            assertEquals("75", repeatVm.uiState.value.rawAmount)
            assertEquals("hoàn tiền", repeatVm.uiState.value.note)
            assertEquals(LocalDate.of(2026, 3, 18), repeatVm.uiState.value.selectedDate)
        }

    @Test
    fun `deeplink prefill respects neutral null type and explicit income or expense`() =
        runTest {
            val neutralVm = createViewModel(EntryRouteArgs(amountVnd = 35_000L, pocketId = 2L, note = "dl"))
            runCurrent()
            assertNull(neutralVm.uiState.value.selectedType)
            assertEquals("35", neutralVm.uiState.value.rawAmount)
            assertEquals(2L, neutralVm.uiState.value.selectedPocketId)
            assertEquals("dl", neutralVm.uiState.value.note)
            assertFalse(neutralVm.uiState.value.canSave)

            val incomeVm = createViewModel(EntryRouteArgs(type = "income", amountVnd = 500_000L))
            runCurrent()
            assertEquals(TransactionType.INCOME, incomeVm.uiState.value.selectedType)
            assertEquals("500", incomeVm.uiState.value.rawAmount)
            assertTrue(incomeVm.uiState.value.canSave)

            val expenseVm = createViewModel(EntryRouteArgs(type = "expense", amountVnd = 25_000L))
            runCurrent()
            assertEquals(TransactionType.EXPENSE, expenseVm.uiState.value.selectedType)
            assertEquals("25", expenseVm.uiState.value.rawAmount)
            assertTrue(expenseVm.uiState.value.canSave)
        }

    @Test
    fun `draft restores within 10 minutes and expires after 10 minutes or negative skew`() =
        runTest {
            val now = clock.nowMillis()
            prefsRepo.update {
                AppPreferences(
                    draft =
                        EntryDraft(
                            rawAmount = "45",
                            type = TransactionType.EXPENSE,
                            pocketId = 2L,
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

            assertEquals("45", vm.uiState.value.rawAmount)
            assertEquals(TransactionType.EXPENSE, vm.uiState.value.selectedType)
            assertEquals(2L, vm.uiState.value.selectedPocketId)
            assertEquals("bún bò", vm.uiState.value.note)

            // Exact 10 minutes (600_000ms) -> restores
            prefsRepo.update {
                it.copy(
                    draft =
                        EntryDraft(
                            rawAmount = "75",
                            type = null,
                            pocketId = 1L,
                            note = "vừa đúng 10p",
                            savedAtMillis = now - 10L * 60_000L,
                        ),
                )
            }
            val atBoundaryVm = createViewModel()
            runCurrent()
            assertEquals("75", atBoundaryVm.uiState.value.rawAmount)
            assertNull(atBoundaryVm.uiState.value.selectedType)

            // Expired draft (11 minutes old) must NOT restore
            prefsRepo.update {
                it.copy(
                    draft =
                        EntryDraft(
                            rawAmount = "99",
                            type = TransactionType.EXPENSE,
                            pocketId = 1L,
                            note = "expired",
                            savedAtMillis = now - 11L * 60_000L,
                        ),
                )
            }
            val expiredVm = createViewModel()
            runCurrent()
            assertEquals("", expiredVm.uiState.value.rawAmount)
            assertEquals("", expiredVm.uiState.value.note)

            // Future savedAtMillis (negative clock skew) -> rejected
            prefsRepo.update {
                it.copy(
                    draft =
                        EntryDraft(
                            rawAmount = "88",
                            type = TransactionType.EXPENSE,
                            pocketId = 1L,
                            note = "future",
                            savedAtMillis = now + 60_000L,
                        ),
                )
            }
            val futureVm = createViewModel()
            runCurrent()
            assertEquals("", futureVm.uiState.value.rawAmount)
        }

    @Test
    fun `quickAddLockedMode hides pre-lock entries recentNotes draft and postSaveSubline`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    AppTestFixtures.txn(
                        id = 5L,
                        type = TransactionType.EXPENSE,
                        amountVnd = 120_000L,
                        pocketId = 1L,
                        note = "Private salary note",
                        occurredAtMillis = now - 60_000L,
                    ),
                ),
            )
            prefsRepo.update {
                it.copy(
                    draft =
                        EntryDraft(
                            rawAmount = "99",
                            type = TransactionType.EXPENSE,
                            pocketId = 1L,
                            note = "Draft note",
                            savedAtMillis = now - 1_000L,
                        ),
                )
            }

            val vm = createViewModel(lockedMode = true)
            runCurrent()

            assertTrue(vm.uiState.value.isQuickAddLockedMode)
            assertEquals(LastSavedDisplay.EmptyToday, vm.uiState.value.lastSavedDisplay)
            assertTrue(
                vm.uiState.value.recentNotes
                    .isEmpty(),
            )
            assertEquals("", vm.uiState.value.rawAmount)
            assertEquals("", vm.uiState.value.note)

            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D3))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            vm.onEvent(EntryEvent.Save)
            runCurrent()

            // Post-save subline stays hidden in locked mode, while current session save appears in LastSavedLine
            assertNull(vm.uiState.value.postSaveSubline)
            assertTrue(vm.uiState.value.lastSavedDisplay is LastSavedDisplay.TransactionSaved)
            val displayed = (vm.uiState.value.lastSavedDisplay as LastSavedDisplay.TransactionSaved).transaction
            assertEquals(Money(30_000L), displayed.amount)

            // Unlock reveals recent notes
            vm.setQuickAddLockedMode(false)
            runCurrent()
            assertFalse(vm.uiState.value.isQuickAddLockedMode)
            assertTrue(
                vm.uiState.value.recentNotes
                    .contains("Private salary note"),
            )
        }

    @Test
    fun `toggleUnit switches K to D sanitizing dot and tr and persists unit`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            assertEquals(AmountUnit.K, vm.uiState.value.unit)
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D1))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.DOT))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.TR))
            assertEquals("1.5tr", vm.uiState.value.rawAmount)

            vm.onEvent(EntryEvent.ToggleUnit)
            runCurrent()
            assertEquals(AmountUnit.D, vm.uiState.value.unit)
            assertEquals("15", vm.uiState.value.rawAmount)
            assertEquals(AmountUnit.D, prefsRepo.getSnapshot().unit)

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D000))
            assertEquals("15000", vm.uiState.value.rawAmount)
        }

    @Test
    fun `midnight day rollover updates todayDate and selectedDate on user interaction`() =
        runTest {
            val vm = createViewModel()
            runCurrent()
            assertEquals(LocalDate.of(2026, 3, 18), vm.uiState.value.todayDate)
            assertEquals(LocalDate.of(2026, 3, 18), vm.uiState.value.selectedDate)

            clock.setLocalDateTime(2026, 3, 19, 0, 5)
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            runCurrent()

            assertEquals(LocalDate.of(2026, 3, 19), vm.uiState.value.todayDate)
            assertEquals(LocalDate.of(2026, 3, 19), vm.uiState.value.selectedDate)
        }

    @Test
    fun `async clearDraft does not overwrite a newer draft typed after save`() =
        runTest {
            val gatedPrefs = GatedClearDraftPreferencesRepository(prefsRepo)
            val vm = createViewModel(preferencesRepo = gatedPrefs)
            runCurrent()

            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D1))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            advanceTimeBy(450L)
            runCurrent()
            assertEquals("10", prefsRepo.getSnapshot().draft?.rawAmount)

            vm.onEvent(EntryEvent.Save)
            runCurrent()
            gatedPrefs.clearDraftStarted.await()

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D7))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            advanceTimeBy(450L)
            runCurrent()
            assertEquals("75", prefsRepo.getSnapshot().draft?.rawAmount)

            gatedPrefs.allowClearDraftToProceed.complete(Unit)
            runCurrent()
            assertEquals("75", prefsRepo.getSnapshot().draft?.rawAmount)
        }

    @Test
    fun `save resets form and becomes ready immediately even when widget refresh is suspended`() =
        runTest {
            val suspendingWidgetHook = SuspendingWidgetRefreshHook()
            val vm = createViewModel(widgetRefresh = suspendingWidgetHook)
            runCurrent()

            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))
            vm.onEvent(EntryEvent.UpdateNote("bánh mì"))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))

            vm.effects.test {
                vm.onEvent(EntryEvent.Save)
                runCurrent()
                assertTrue(awaitItem() is EntryEffect.PlaySaveFeedback)
                cancelAndIgnoreRemainingEvents()
            }

            assertFalse(suspendingWidgetHook.completed)
            assertFalse(vm.uiState.value.isSaving)
            assertEquals("", vm.uiState.value.rawAmount)
            assertNull(vm.uiState.value.selectedType)
            assertEquals(AmountParseResult.Empty, vm.uiState.value.parseResult)
            assertEquals("", vm.uiState.value.note)

            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D9))
            vm.onEvent(EntryEvent.SelectType(TransactionType.INCOME))
            assertEquals("9", vm.uiState.value.rawAmount)
            assertTrue(vm.uiState.value.canSave)

            suspendingWidgetHook.allowFinish.complete(Unit)
            runCurrent()
            assertTrue(suspendingWidgetHook.completed)
            assertEquals(1, shortcutHook.refreshCount)
        }

    @Test
    fun `rapid double Save while isSaving is true does not submit a second transaction`() =
        runTest {
            val gatedRepo = GatedInsertTransactionRepository(txnRepo)
            val vm = createViewModel(transactionRepo = gatedRepo)
            runCurrent()

            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))

            vm.onEvent(EntryEvent.Save)
            runCurrent()
            gatedRepo.insertStarted.await()

            assertTrue(vm.uiState.value.isSaving)
            assertEquals(1, gatedRepo.insertCalls)

            vm.onEvent(EntryEvent.Save)
            runCurrent()
            assertEquals(1, gatedRepo.insertCalls)

            gatedRepo.allowInsert.complete(Unit)
            runCurrent()

            assertFalse(vm.uiState.value.isSaving)
            assertEquals(1, txnRepo.countAll())
        }

    @Test
    fun `concurrent typing while save is in flight preserves new input on completion`() =
        runTest {
            val gatedRepo = GatedInsertTransactionRepository(txnRepo)
            val vm = createViewModel(transactionRepo = gatedRepo)
            runCurrent()

            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            vm.onEvent(EntryEvent.Save)
            runCurrent()

            assertTrue(gatedRepo.insertStarted.isCompleted)
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D3))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D0))
            assertEquals("30", vm.uiState.value.rawAmount)

            gatedRepo.allowInsert.complete(Unit)
            runCurrent()

            assertEquals("30", vm.uiState.value.rawAmount)
            assertEquals(1, txnRepo.snapshot().size)
        }

    @Test
    fun `setQuickAddLockedMode true during async init does not leak pre-fetched recentNotes`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    AppTestFixtures.txn(
                        id = 5L,
                        type = TransactionType.EXPENSE,
                        amountVnd = 120_000L,
                        pocketId = 1L,
                        note = "Private salary note",
                        occurredAtMillis = now - 60_000L,
                    ),
                ),
            )
            val gatedNotesRepo = GatedGetAllNotesTransactionRepository(txnRepo)
            val vm = createViewModel(lockedMode = false, transactionRepo = gatedNotesRepo)
            runCurrent()
            gatedNotesRepo.notesStarted.await()

            // User locks app while async init is in-flight after fetching notes
            vm.setQuickAddLockedMode(true)
            assertTrue(vm.uiState.value.isQuickAddLockedMode)
            assertTrue(
                vm.uiState.value.recentNotes
                    .isEmpty(),
            )

            gatedNotesRepo.allowNotesReturn.complete(Unit)
            runCurrent()

            assertTrue(vm.uiState.value.isQuickAddLockedMode)
            assertTrue(
                "Locked quick-add must not display pre-lock recentNotes: ${vm.uiState.value.recentNotes}",
                vm.uiState.value.recentNotes
                    .isEmpty(),
            )
        }

    @Test
    fun `early keypress before async init completes still applies persisted D unit preference`() =
        runTest {
            prefsRepo.update { it.copy(unit = AmountUnit.D) }
            val gatedPrefs = GatedGetSnapshotPreferencesRepository(prefsRepo)
            val vm = createViewModel(preferencesRepo = gatedPrefs)
            runCurrent()
            gatedPrefs.snapshotStarted.await()

            // User types "25" before initializeInputsAndNotes finishes
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D2))
            vm.onEvent(EntryEvent.OnKeypadToken(KeypadToken.D5))
            vm.onEvent(EntryEvent.SelectType(TransactionType.EXPENSE))

            gatedPrefs.allowSnapshotReturn.complete(Unit)
            runCurrent()

            assertEquals(AmountUnit.D, vm.uiState.value.unit)
            assertEquals(AmountParseResult.Valid(Money(25L)), vm.uiState.value.parseResult)
        }

    private class GatedGetAllNotesTransactionRepository(
        private val delegate: TransactionRepository,
    ) : TransactionRepository by delegate {
        val notesStarted = CompletableDeferred<Unit>()
        val allowNotesReturn = CompletableDeferred<Unit>()

        override suspend fun getAllNotes(limit: Int): List<String> {
            if (!notesStarted.isCompleted) {
                notesStarted.complete(Unit)
            }
            allowNotesReturn.await()
            return delegate.getAllNotes(limit)
        }
    }

    private class GatedGetSnapshotPreferencesRepository(
        private val delegate: PreferencesRepository,
    ) : PreferencesRepository by delegate {
        val snapshotStarted = CompletableDeferred<Unit>()
        val allowSnapshotReturn = CompletableDeferred<Unit>()

        override suspend fun getSnapshot(): AppPreferences {
            if (!snapshotStarted.isCompleted) {
                snapshotStarted.complete(Unit)
            }
            allowSnapshotReturn.await()
            return delegate.getSnapshot()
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
}

package com.magicpocket.app.feature.pockets

import app.cash.turbine.test
import com.magicpocket.app.R
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.AppTestFixtures
import com.magicpocket.app.testutil.FakeAppPocketRepository
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.app.testutil.FakeWidgetRefreshHook
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.ReconcilePocketBalance
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class PocketsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var clock: AppTestClock
    private lateinit var txnRepo: FakeAppTransactionRepository
    private lateinit var pocketRepo: FakeAppPocketRepository
    private lateinit var prefsRepo: FakeAppPreferencesRepository
    private lateinit var widgetHook: FakeWidgetRefreshHook

    @Before
    fun setUp() {
        clock = AppTestClock()
        txnRepo = FakeAppTransactionRepository()
        pocketRepo = FakeAppPocketRepository(txnRepo)
        prefsRepo = FakeAppPreferencesRepository()
        widgetHook = FakeWidgetRefreshHook()

        pocketRepo.seed(
            listOf(
                AppTestFixtures.cashPocket,
                AppTestFixtures.bankPocket,
                AppTestFixtures.archivedPocket,
            ),
        )
    }

    private fun createViewModel(): PocketsViewModel {
        val addTxn = AddTransaction(txnRepo, pocketRepo, prefsRepo, clock)
        val reconcile = ReconcilePocketBalance(pocketRepo, addTxn)
        val deleteTxn = DeleteTransaction(txnRepo)
        return PocketsViewModel(
            pocketRepository = pocketRepo,
            transactionRepository = txnRepo,
            reconcilePocketBalance = reconcile,
            deleteTransaction = deleteTxn,
            widgetRefreshHook = widgetHook,
            clock = clock,
        )
    }

    @Test
    fun `tier 1 computes active balances total and per-pocket monthly summaries excluding adjustments`() =
        runTest {
            val marchNow = clock.nowMillis()
            val febMillis =
                LocalDateTime
                    .of(2026, 2, 15, 12, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()

            txnRepo.seed(
                listOf(
                    // Cash in March: +500k income, -150k expense, +200k adj -> balance = 1_000k + 550k = 1_550k
                    AppTestFixtures.txn(
                        1L,
                        TransactionType.INCOME,
                        500_000L,
                        pocketId = 1L,
                        occurredAtMillis = marchNow,
                    ),
                    AppTestFixtures.txn(
                        2L,
                        TransactionType.EXPENSE,
                        150_000L,
                        pocketId = 1L,
                        occurredAtMillis = marchNow,
                    ),
                    AppTestFixtures.txn(
                        3L,
                        TransactionType.ADJUSTMENT,
                        200_000L,
                        pocketId = 1L,
                        occurredAtMillis = marchNow,
                    ),
                    // Bank in March: -300k expense; in Feb: +1_000k income -> balance = 5_000k + 700k = 5_700k
                    AppTestFixtures.txn(
                        4L,
                        TransactionType.EXPENSE,
                        300_000L,
                        pocketId = 2L,
                        occurredAtMillis = marchNow,
                    ),
                    AppTestFixtures.txn(
                        5L,
                        TransactionType.INCOME,
                        1_000_000L,
                        pocketId = 2L,
                        occurredAtMillis = febMillis,
                    ),
                ),
            )

            val vm = createViewModel()
            runCurrent()

            val state = vm.uiState.value
            assertEquals(YearMonth.of(2026, 3), state.selectedMonth)
            assertFalse(state.canGoNextMonth)
            // Total balance sums active pockets only (1_550_000 + 5_700_000 = 7_250_000), excludes archivedPocket
            assertEquals(Money(7_250_000L), state.totalBalance)
            assertEquals(2, state.activePockets.size)
            assertEquals(1, state.archivedPockets.size)

            val cashItem = state.activePockets.first { it.item.pocket.id == 1L }
            assertEquals(Money(1_550_000L), cashItem.item.balance)
            assertEquals(Money(500_000L), cashItem.monthlyIncome)
            assertEquals(Money(150_000L), cashItem.monthlyExpense)

            val bankItem = state.activePockets.first { it.item.pocket.id == 2L }
            assertEquals(Money(5_700_000L), bankItem.item.balance)
            assertEquals(Money.ZERO, bankItem.monthlyIncome)
            assertEquals(Money(300_000L), bankItem.monthlyExpense)

            // Navigate to previous month (Feb 2026) -> updates per-pocket monthly Thu/Chi and enables NextMonth
            vm.onEvent(PocketsEvent.PreviousMonth)
            runCurrent()
            val febState = vm.uiState.value
            assertEquals(YearMonth.of(2026, 2), febState.selectedMonth)
            assertTrue(febState.canGoNextMonth)
            assertEquals(
                Money(1_000_000L),
                febState.activePockets.first { it.item.pocket.id == 2L }.monthlyIncome,
            )
            assertEquals(
                Money.ZERO,
                febState.activePockets.first { it.item.pocket.id == 1L }.monthlyIncome,
            )

            // NextMonth returns to March and caps at current month
            vm.onEvent(PocketsEvent.NextMonth)
            runCurrent()
            assertEquals(YearMonth.of(2026, 3), vm.uiState.value.selectedMonth)
            assertFalse(vm.uiState.value.canGoNextMonth)
            vm.onEvent(PocketsEvent.NextMonth)
            runCurrent()
            assertEquals(YearMonth.of(2026, 3), vm.uiState.value.selectedMonth)
        }

    @Test
    fun `add edit reorder archive unarchive and delete pocket flows update state and enforce guards`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            // Add new pocket
            vm.onEvent(PocketsEvent.OpenAddDialog)
            assertTrue(vm.uiState.value.showEditorDialog)
            vm.onEvent(PocketsEvent.SavePocket("Ví MoMo", PocketKind.EWALLET, 250_000L))
            runCurrent()

            assertFalse(vm.uiState.value.showEditorDialog)
            assertEquals(3, vm.uiState.value.activePockets.size)
            val momo =
                vm.uiState.value.activePockets
                    .last()
                    .item.pocket
            assertEquals("Ví MoMo", momo.name)
            assertEquals(Money(6_250_000L), vm.uiState.value.totalBalance)

            // Invalid blank name emits ShowMessage and keeps dialog open
            vm.onEvent(PocketsEvent.OpenAddDialog)
            vm.effects.test {
                vm.onEvent(PocketsEvent.SavePocket("   ", PocketKind.CASH, 0L))
                runCurrent()
                assertTrue(awaitItem() is PocketsEffect.ShowMessage)
                assertTrue(vm.uiState.value.showEditorDialog)
                cancelAndIgnoreRemainingEvents()
            }
            vm.onEvent(PocketsEvent.CloseEditorDialog)

            // Edit pocket
            vm.onEvent(PocketsEvent.OpenEditDialog(momo))
            vm.onEvent(PocketsEvent.SavePocket("MoMo Chính", PocketKind.EWALLET, 300_000L))
            runCurrent()
            assertEquals(
                "MoMo Chính",
                vm.uiState.value.activePockets
                    .last()
                    .item.pocket.name,
            )

            // Reorder: move MoMo up twice -> becomes index 0
            vm.onEvent(PocketsEvent.MovePocketUp(momo.id))
            runCurrent()
            assertEquals(
                momo.id,
                vm.uiState.value.activePockets[1]
                    .item.pocket.id,
            )
            vm.onEvent(PocketsEvent.MovePocketUp(momo.id))
            runCurrent()
            assertEquals(
                momo.id,
                vm.uiState.value.activePockets[0]
                    .item.pocket.id,
            )
            vm.onEvent(PocketsEvent.MovePocketDown(momo.id))
            runCurrent()
            assertEquals(
                momo.id,
                vm.uiState.value.activePockets[1]
                    .item.pocket.id,
            )

            // Archive & toggle archived section & unarchive
            vm.onEvent(PocketsEvent.ArchivePocket(momo.id))
            runCurrent()
            assertEquals(2, vm.uiState.value.activePockets.size)
            assertEquals(2, vm.uiState.value.archivedPockets.size)

            assertFalse(vm.uiState.value.isArchivedExpanded)
            vm.onEvent(PocketsEvent.ToggleArchivedExpanded)
            assertTrue(vm.uiState.value.isArchivedExpanded)

            val archivedMomo =
                vm.uiState.value.archivedPockets
                    .first { it.pocket.id == momo.id }
                    .pocket
            vm.onEvent(PocketsEvent.UnarchivePocket(archivedMomo))
            runCurrent()
            assertEquals(3, vm.uiState.value.activePockets.size)

            // Delete unused pocket succeeds
            vm.effects.test {
                vm.onEvent(PocketsEvent.DeletePocket(momo.id))
                runCurrent()
                val msg = awaitItem() as PocketsEffect.ShowMessage
                assertEquals(UiText.StringResource(R.string.pocket_deleted_notice), msg.message)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(2, vm.uiState.value.activePockets.size)

            // Protect last active pocket
            vm.onEvent(PocketsEvent.ArchivePocket(2L))
            runCurrent()
            assertEquals(1, vm.uiState.value.activePockets.size)
            vm.effects.test {
                vm.onEvent(PocketsEvent.ArchivePocket(1L))
                runCurrent()
                assertTrue(awaitItem() is PocketsEffect.ShowMessage)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, vm.uiState.value.activePockets.size)
        }

    @Test
    fun `tier 1 balance adjustment updates balance and supports undo`() =
        runTest {
            val vm = createViewModel()
            runCurrent()

            val cashItem =
                vm.uiState.value.activePockets
                    .first { it.item.pocket.id == 1L }
                    .item
            vm.onEvent(PocketsEvent.OpenAdjustDialog(cashItem))
            assertEquals(cashItem, vm.uiState.value.adjustingPocket)

            vm.effects.test {
                vm.onEvent(PocketsEvent.ConfirmAdjustBalance(1L, 1_350_000L, "Kiểm đếm"))
                runCurrent()
                val snackbar = awaitItem() as PocketsEffect.ShowAdjustmentUndoSnackbar
                assertEquals(TransactionType.ADJUSTMENT, snackbar.transaction.type)
                assertEquals(Money(350_000L), snackbar.transaction.amount)
                assertNull(vm.uiState.value.adjustingPocket)
                assertEquals(
                    Money(1_350_000L),
                    vm.uiState.value.activePockets
                        .first { it.item.pocket.id == 1L }
                        .item.balance,
                )

                vm.onEvent(PocketsEvent.UndoAdjustBalance(snackbar.transaction))
                runCurrent()
                assertEquals(
                    Money(1_000_000L),
                    vm.uiState.value.activePockets
                        .first { it.item.pocket.id == 1L }
                        .item.balance,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }
}

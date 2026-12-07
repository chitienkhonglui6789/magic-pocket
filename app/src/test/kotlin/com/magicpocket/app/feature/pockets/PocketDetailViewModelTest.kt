package com.magicpocket.app.feature.pockets

import app.cash.turbine.test
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.AppTestFixtures
import com.magicpocket.app.testutil.FakeAppPocketRepository
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.app.testutil.FakeWidgetRefreshHook
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.ReconcilePocketBalance
import com.magicpocket.domain.usecase.RestoreDeletedTransaction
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

@OptIn(ExperimentalCoroutinesApi::class)
class PocketDetailViewModelTest {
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

    private fun createViewModel(pocketId: Long = 1L): PocketDetailViewModel {
        val addTxn = AddTransaction(txnRepo, pocketRepo, prefsRepo, clock)
        val reconcile = ReconcilePocketBalance(pocketRepo, addTxn)
        val deleteTxn = DeleteTransaction(txnRepo)
        val restoreTxn = RestoreDeletedTransaction(txnRepo)
        return PocketDetailViewModel(
            pocketId = pocketId,
            pocketRepository = pocketRepo,
            transactionRepository = txnRepo,
            reconcilePocketBalance = reconcile,
            deleteTransactionUseCase = deleteTxn,
            restoreDeletedTransaction = restoreTxn,
            widgetRefreshHook = widgetHook,
            clock = clock,
        )
    }

    @Test
    fun `tier 2 excludes adjustments from monthly and day net totals while listing adjustments in All`() =
        runTest {
            val day1 = clock.nowMillis()
            val day2 =
                LocalDateTime
                    .of(2026, 3, 17, 14, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()

            txnRepo.seed(
                listOf(
                    // Day 1 (Mar 18): +500k income, -120k expense, +200k adjustment -> day net = +380k
                    AppTestFixtures.txn(
                        1L,
                        TransactionType.INCOME,
                        500_000L,
                        pocketId = 1L,
                        note = "Thưởng",
                        occurredAtMillis = day1,
                    ),
                    AppTestFixtures.txn(
                        2L,
                        TransactionType.EXPENSE,
                        120_000L,
                        pocketId = 1L,
                        note = "Bún chả",
                        occurredAtMillis = day1,
                    ),
                    AppTestFixtures.txn(
                        3L,
                        TransactionType.ADJUSTMENT,
                        200_000L,
                        pocketId = 1L,
                        note = "Kiểm đếm",
                        occurredAtMillis = day1,
                    ),
                    // Day 2 (Mar 17): ONLY adjustment -> dayNetTotal must be null
                    AppTestFixtures.txn(
                        4L,
                        TransactionType.ADJUSTMENT,
                        -50_000L,
                        pocketId = 1L,
                        note = "Chỉnh ngày trước",
                        occurredAtMillis = day2,
                    ),
                    // Other pocket transaction must never appear in pocket 1 detail
                    AppTestFixtures.txn(
                        5L,
                        TransactionType.EXPENSE,
                        900_000L,
                        pocketId = 2L,
                        note = "Ngân hàng",
                        occurredAtMillis = day1,
                    ),
                ),
            )

            val vm = createViewModel(pocketId = 1L)
            runCurrent()

            val state = vm.uiState.value
            assertEquals(Money(1_000_000L + 530_000L), state.pocket?.balance)
            assertEquals(Money(500_000L), state.monthlyIncome)
            assertEquals(Money(120_000L), state.monthlyExpense)
            assertEquals(2, state.dayGroups.size)

            val groupDay1 = state.dayGroups[0]
            assertEquals(Money(380_000L), groupDay1.dayNetTotal)
            assertEquals(3, groupDay1.transactions.size)

            val groupDay2 = state.dayGroups[1]
            assertNull(groupDay2.dayNetTotal)
            assertEquals(1, groupDay2.transactions.size)

            // Type filter EXPENSE excludes INCOME & ADJUSTMENT
            vm.onEvent(PocketDetailEvent.SelectTypeFilter(TransactionType.EXPENSE))
            runCurrent()
            assertEquals(1, vm.uiState.value.dayGroups.size)
            assertEquals(
                listOf(2L),
                vm.uiState.value.dayGroups
                    .first()
                    .transactions
                    .map { it.transaction.id },
            )

            // Type filter INCOME excludes EXPENSE & ADJUSTMENT
            vm.onEvent(PocketDetailEvent.SelectTypeFilter(TransactionType.INCOME))
            runCurrent()
            assertEquals(
                listOf(1L),
                vm.uiState.value.dayGroups
                    .first()
                    .transactions
                    .map { it.transaction.id },
            )

            // Back to All -> search by note and amount shorthand
            vm.onEvent(PocketDetailEvent.SelectTypeFilter(null))
            vm.onEvent(PocketDetailEvent.SearchQueryChanged("120k"))
            runCurrent()
            assertEquals(
                listOf(2L),
                vm.uiState.value.dayGroups
                    .first()
                    .transactions
                    .map { it.transaction.id },
            )

            vm.onEvent(PocketDetailEvent.SearchQueryChanged("bún"))
            runCurrent()
            assertEquals(
                listOf(2L),
                vm.uiState.value.dayGroups
                    .first()
                    .transactions
                    .map { it.transaction.id },
            )
        }

    @Test
    fun `tap and repeat emit navigation only for non-adjustment rows`() =
        runTest {
            val expense = AppTestFixtures.txn(10L, TransactionType.EXPENSE, 50_000L, pocketId = 1L)
            val adj = AppTestFixtures.txn(11L, TransactionType.ADJUSTMENT, 100_000L, pocketId = 1L)
            txnRepo.seed(listOf(expense, adj))

            val vm = createViewModel(pocketId = 1L)
            runCurrent()

            vm.effects.test {
                vm.onEvent(PocketDetailEvent.TapTransaction(adj))
                vm.onEvent(PocketDetailEvent.RepeatTransaction(adj))
                runCurrent()
                expectNoEvents()

                vm.onEvent(PocketDetailEvent.TapTransaction(expense))
                runCurrent()
                assertEquals(PocketDetailEffect.NavigateToEdit(10L), awaitItem())

                vm.onEvent(PocketDetailEvent.RepeatTransaction(expense))
                runCurrent()
                assertEquals(PocketDetailEffect.NavigateToRepeat(10L), awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `swipe delete and undo restores exact transaction id and balance`() =
        runTest {
            val tx = AppTestFixtures.txn(42L, TransactionType.EXPENSE, 200_000L, pocketId = 1L, note = "Ăn tối")
            txnRepo.seed(listOf(tx))

            val vm = createViewModel(pocketId = 1L)
            runCurrent()
            assertEquals(
                Money(800_000L),
                vm.uiState.value.pocket
                    ?.balance,
            )

            vm.effects.test {
                vm.onEvent(PocketDetailEvent.DeleteTransaction(tx))
                runCurrent()
                assertEquals(PocketDetailEffect.ShowDeletedUndoSnackbar, awaitItem())
                assertEquals(
                    Money(1_000_000L),
                    vm.uiState.value.pocket
                        ?.balance,
                )
                assertNull(txnRepo.getById(42L))

                vm.onEvent(PocketDetailEvent.UndoDelete)
                runCurrent()
                assertEquals(
                    Money(800_000L),
                    vm.uiState.value.pocket
                        ?.balance,
                )
                assertEquals(tx, txnRepo.getById(42L))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `1-tap balance adjust updates balance immediately and archived pocket blocks adjust dialog`() =
        runTest {
            val vm = createViewModel(pocketId = 1L)
            runCurrent()

            vm.onEvent(PocketDetailEvent.OpenAdjustDialog)
            assertTrue(vm.uiState.value.showAdjustDialog)

            vm.effects.test {
                vm.onEvent(PocketDetailEvent.ConfirmAdjustBalance(actualBalanceVnd = 750_000L, note = "Chốt sổ"))
                runCurrent()
                val snackbar = awaitItem() as PocketDetailEffect.ShowAdjustmentUndoSnackbar
                assertEquals(Money(-250_000L), snackbar.transaction.amount)
                assertFalse(vm.uiState.value.showAdjustDialog)
                assertEquals(
                    Money(750_000L),
                    vm.uiState.value.pocket
                        ?.balance,
                )
                assertEquals(Money.ZERO, vm.uiState.value.monthlyExpense)

                vm.onEvent(PocketDetailEvent.UndoAdjustBalance(snackbar.transaction))
                runCurrent()
                assertEquals(
                    Money(1_000_000L),
                    vm.uiState.value.pocket
                        ?.balance,
                )
                cancelAndIgnoreRemainingEvents()
            }

            // Archived pocket cannot open adjust dialog
            val archivedVm = createViewModel(pocketId = 3L)
            runCurrent()
            archivedVm.onEvent(PocketDetailEvent.OpenAdjustDialog)
            assertFalse(archivedVm.uiState.value.showAdjustDialog)
        }

    @Test
    fun `deleting unused pocket emits NavigateBack and pagination checks limit plus 1`() =
        runTest {
            // 1) Pagination: 81 transactions -> initial 80 with canLoadMore=true, then LoadMore -> 81 with false
            val base = clock.nowMillis()
            val txns =
                (1..81).map { i ->
                    AppTestFixtures.txn(
                        id = i.toLong(),
                        type = TransactionType.EXPENSE,
                        amountVnd = 1_000L,
                        pocketId = 1L,
                        occurredAtMillis = base - i * 1_000L,
                    )
                }
            txnRepo.seed(txns)

            val pagedVm = createViewModel(pocketId = 1L)
            runCurrent()
            val totalDisplayed =
                pagedVm.uiState.value.dayGroups
                    .sumOf { it.transactions.size }
            assertEquals(PocketDetailViewModel.PAGE_SIZE, totalDisplayed)
            assertTrue(pagedVm.uiState.value.canLoadMore)

            pagedVm.onEvent(PocketDetailEvent.LoadMore)
            runCurrent()
            val afterLoadMore =
                pagedVm.uiState.value.dayGroups
                    .sumOf { it.transactions.size }
            assertEquals(81, afterLoadMore)
            assertFalse(pagedVm.uiState.value.canLoadMore)

            // 2) Unused pocket deletion emits NavigateBack
            val unusedPocketVm = createViewModel(pocketId = 2L)
            runCurrent()
            assertTrue(unusedPocketVm.uiState.value.canDelete)

            unusedPocketVm.onEvent(PocketDetailEvent.OpenEditDialog)
            assertTrue(unusedPocketVm.uiState.value.showEditorDialog)
            unusedPocketVm.onEvent(PocketDetailEvent.SavePocket("Ngân hàng mới", PocketKind.BANK, 4_000_000L))
            runCurrent()
            assertEquals(
                "Ngân hàng mới",
                unusedPocketVm.uiState.value.pocket
                    ?.pocket
                    ?.name,
            )

            unusedPocketVm.effects.test {
                unusedPocketVm.onEvent(PocketDetailEvent.DeletePocket)
                runCurrent()
                assertTrue(awaitItem() is PocketDetailEffect.ShowMessage)
                assertEquals(PocketDetailEffect.NavigateBack, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertNull(pocketRepo.getById(2L))
        }

    @Test
    fun `exact 80 rows reports canLoadMore false while 81 rows reports true`() =
        runTest {
            val base = clock.nowMillis()
            val txns =
                (1..80).map { i ->
                    AppTestFixtures.txn(
                        id = i.toLong(),
                        type = TransactionType.EXPENSE,
                        amountVnd = 1_000L,
                        pocketId = 1L,
                        occurredAtMillis = base - i * 1_000L,
                    )
                }
            txnRepo.seed(txns)

            val vm = createViewModel(pocketId = 1L)
            runCurrent()
            assertEquals(
                80,
                vm.uiState.value.dayGroups
                    .sumOf { it.transactions.size },
            )
            assertFalse(vm.uiState.value.canLoadMore)
        }
}

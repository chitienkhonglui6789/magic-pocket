package com.magicpocket.domain.usecase

import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.ReminderState
import com.magicpocket.domain.model.ReminderStatus
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.testutil.DomainTestFixtures
import com.magicpocket.domain.testutil.FakeCategoryRepository
import com.magicpocket.domain.testutil.FakePocketRepository
import com.magicpocket.domain.testutil.FakePreferencesRepository
import com.magicpocket.domain.testutil.FakeTransactionRepository
import com.magicpocket.domain.testutil.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BalanceAndTransactionTest {
    private lateinit var clock: TestClock
    private lateinit var txnRepo: FakeTransactionRepository
    private lateinit var pocketRepo: FakePocketRepository
    private lateinit var categoryRepo: FakeCategoryRepository
    private lateinit var prefsRepo: FakePreferencesRepository
    private lateinit var addTransaction: AddTransaction
    private lateinit var updateTransaction: UpdateTransaction
    private lateinit var deleteTransaction: DeleteTransaction
    private lateinit var restoreDeletedTransaction: RestoreDeletedTransaction
    private lateinit var reconcilePocketBalance: ReconcilePocketBalance

    @Before
    fun setUp() {
        clock = TestClock()
        txnRepo = FakeTransactionRepository()
        pocketRepo = FakePocketRepository(txnRepo)
        categoryRepo = FakeCategoryRepository(txnRepo)
        prefsRepo = FakePreferencesRepository()

        pocketRepo.seed(
            listOf(
                DomainTestFixtures.cashPocket,
                DomainTestFixtures.bankPocket,
                DomainTestFixtures.archivedPocket,
            ),
        )
        categoryRepo.seed(DomainTestFixtures.defaultCategories)

        addTransaction = AddTransaction(txnRepo, pocketRepo, categoryRepo, prefsRepo, clock)
        updateTransaction = UpdateTransaction(txnRepo, pocketRepo, categoryRepo, prefsRepo, clock)
        deleteTransaction = DeleteTransaction(txnRepo, prefsRepo, clock)
        restoreDeletedTransaction = RestoreDeletedTransaction(txnRepo, prefsRepo, clock)
        reconcilePocketBalance = ReconcilePocketBalance(pocketRepo, addTransaction)
    }

    @Test
    fun `addTransaction updates pocket balances for expense income and transfer preserving total`() =
        runTest {
            val initialTotal =
                pocketRepo.getBalanceById(1L)!!.amountVnd + pocketRepo.getBalanceById(2L)!!.amountVnd

            val expenseRes =
                addTransaction(
                    AddTransactionRequest(
                        type = TransactionType.EXPENSE,
                        amount = Money(150_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        note = "  Cơm trưa  ",
                    ),
                )
            assertTrue(expenseRes is AppResult.Success)
            assertEquals("Cơm trưa", (expenseRes as AppResult.Success).value.transaction.note)
            assertEquals(Money(850_000L), pocketRepo.getBalanceById(1L))

            val incomeRes =
                addTransaction(
                    AddTransactionRequest(
                        type = TransactionType.INCOME,
                        amount = Money(2_000_000L),
                        categoryId = 11L,
                        pocketId = 2L,
                        note = "   ",
                    ),
                )
            assertTrue(incomeRes is AppResult.Success)
            assertNull((incomeRes as AppResult.Success).value.transaction.note)
            assertEquals(Money(7_000_000L), pocketRepo.getBalanceById(2L))

            val beforeTransferTotal =
                pocketRepo.getBalanceById(1L)!!.amountVnd + pocketRepo.getBalanceById(2L)!!.amountVnd
            assertEquals(initialTotal - 150_000L + 2_000_000L, beforeTransferTotal)

            val transferRes =
                addTransaction(
                    AddTransactionRequest(
                        type = TransactionType.TRANSFER,
                        amount = Money(300_000L),
                        categoryId = null,
                        pocketId = 2L,
                        toPocketId = 1L,
                    ),
                )
            assertTrue(transferRes is AppResult.Success)
            assertEquals(Money(1_150_000L), pocketRepo.getBalanceById(1L))
            assertEquals(Money(6_700_000L), pocketRepo.getBalanceById(2L))

            val afterTransferTotal =
                pocketRepo.getBalanceById(1L)!!.amountVnd + pocketRepo.getBalanceById(2L)!!.amountVnd
            assertEquals(beforeTransferTotal, afterTransferTotal)

            val prefs = prefsRepo.getSnapshot()
            assertEquals(3, prefs.savedEntryCount)
            assertEquals(2L, prefs.lastSelectedPocketId)
        }

    @Test
    fun `addTransaction enforces amount note pocket transfer and category invariants`() =
        runTest {
            assertEquals(
                AppError.Validation(ValidationError.INVALID_AMOUNT),
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.EXPENSE, Money.ZERO, 1L, 1L),
                    ) as AppResult.Failure
                ).error,
            )
            assertEquals(
                AppError.Validation(ValidationError.INVALID_AMOUNT),
                (
                    addTransaction(
                        AddTransactionRequest(
                            TransactionType.EXPENSE,
                            Money(Money.MAX_AMOUNT.amountVnd + 1L),
                            1L,
                            1L,
                        ),
                    ) as AppResult.Failure
                ).error,
            )

            // Note validation: 200 ok, 201 rejected
            val ok200 =
                addTransaction(
                    AddTransactionRequest(
                        TransactionType.EXPENSE,
                        Money(10_000L),
                        1L,
                        1L,
                        note = "a".repeat(NoteNormalizer.MAX_NOTE_LENGTH),
                    ),
                )
            assertTrue(ok200 is AppResult.Success)

            val bad201 =
                addTransaction(
                    AddTransactionRequest(
                        TransactionType.EXPENSE,
                        Money(10_000L),
                        1L,
                        1L,
                        note = "a".repeat(NoteNormalizer.MAX_NOTE_LENGTH + 1),
                    ),
                )
            assertEquals(AppError.Validation(ValidationError.INVALID_NOTE), (bad201 as AppResult.Failure).error)

            // Archived pocket
            val archivedRes =
                addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(10_000L), 1L, 3L))
            assertEquals(AppError.Validation(ValidationError.ARCHIVED_POCKET), (archivedRes as AppResult.Failure).error)

            // Same-pocket transfer & missing target
            val sameTransfer =
                addTransaction(
                    AddTransactionRequest(TransactionType.TRANSFER, Money(10_000L), null, 1L, toPocketId = 1L),
                )
            assertEquals(
                AppError.Validation(ValidationError.SAME_POCKET_TRANSFER),
                (sameTransfer as AppResult.Failure).error,
            )

            // Hidden or wrong-kind category, or category on transfer
            val hiddenCat =
                addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(10_000L), 8L, 1L))
            assertEquals(
                AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY),
                (hiddenCat as AppResult.Failure).error,
            )
            val wrongKindCat =
                addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(10_000L), 11L, 1L))
            assertEquals(
                AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY),
                (wrongKindCat as AppResult.Failure).error,
            )
            val transferWithCat =
                addTransaction(
                    AddTransactionRequest(TransactionType.TRANSFER, Money(10_000L), 1L, 1L, toPocketId = 2L),
                )
            assertEquals(
                AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY),
                (transferWithCat as AppResult.Failure).error,
            )
        }

    @Test
    fun `reconcilePocketBalance creates positive and negative adjustments and rejects zero delta`() =
        runTest {
            // Current cash balance = 1_000_000
            val zeroRes = reconcilePocketBalance(pocketId = 1L, actualBalance = Money(1_000_000L))
            assertEquals(AppError.Validation(ValidationError.ZERO_ADJUSTMENT), (zeroRes as AppResult.Failure).error)
            assertEquals(0, txnRepo.countAll())

            // Reconcile upward to 1_250_000 -> +250_000
            val upRes = reconcilePocketBalance(pocketId = 1L, actualBalance = Money(1_250_000L), note = "Kiểm đếm")
            assertTrue(upRes is AppResult.Success)
            val upTxn = (upRes as AppResult.Success).value.transaction
            assertEquals(TransactionType.ADJUSTMENT, upTxn.type)
            assertEquals(Money(250_000L), upTxn.amount)
            assertEquals(Money(1_250_000L), pocketRepo.getBalanceById(1L))

            // Reconcile downward to 900_000 -> -350_000
            val downRes = reconcilePocketBalance(pocketId = 1L, actualBalance = Money(900_000L))
            assertTrue(downRes is AppResult.Success)
            val downTxn = (downRes as AppResult.Success).value.transaction
            assertEquals(TransactionType.ADJUSTMENT, downTxn.type)
            assertEquals(Money(-350_000L), downTxn.amount)
            assertEquals(Money(900_000L), pocketRepo.getBalanceById(1L))
        }

    @Test
    fun `updateTransaction deleteTransaction and restoreDeletedTransaction preserve balance and exact id`() =
        runTest {
            val added =
                (
                    addTransaction(
                        AddTransactionRequest(
                            type = TransactionType.EXPENSE,
                            amount = Money(100_000L),
                            categoryId = 1L,
                            pocketId = 1L,
                            note = "Ban đầu",
                        ),
                    ) as AppResult.Success
                ).value.transaction

            assertEquals(Money(900_000L), pocketRepo.getBalanceById(1L))

            clock.advanceMillis(60_000L)
            val updated =
                (
                    updateTransaction(
                        UpdateTransactionRequest(
                            id = added.id,
                            type = TransactionType.EXPENSE,
                            amount = Money(250_000L),
                            categoryId = 2L,
                            pocketId = 1L,
                            note = "Đã sửa",
                            occurredAtMillis = added.occurredAtMillis,
                        ),
                    ) as AppResult.Success
                ).value.transaction

            assertEquals(added.id, updated.id)
            assertEquals(Money(750_000L), pocketRepo.getBalanceById(1L))

            val deleted = (deleteTransaction(updated.id) as AppResult.Success).value
            assertEquals(updated, deleted)
            assertNull(txnRepo.getById(updated.id))
            assertEquals(Money(1_000_000L), pocketRepo.getBalanceById(1L))

            val restored = (restoreDeletedTransaction(deleted) as AppResult.Success).value.transaction
            assertEquals(deleted.id, restored.id)
            assertEquals(deleted.createdAtMillis, restored.createdAtMillis)
            assertEquals(deleted.updatedAtMillis, restored.updatedAtMillis)
            assertEquals(Money(750_000L), pocketRepo.getBalanceById(1L))
        }

    @Test
    fun `addTransaction resets paused reminder to active but never reactivates stopped reminder`() =
        runTest {
            prefsRepo.update {
                AppPreferences(
                    reminderState =
                        ReminderState(
                            status = ReminderStatus.PAUSED,
                            consecutiveIgnored = 2,
                            pausedUntilEpochDay = 20_600L,
                        ),
                )
            }
            addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(20_000L), 1L, 1L))
            val afterPaused = prefsRepo.getSnapshot().reminderState
            assertEquals(ReminderStatus.ACTIVE, afterPaused.status)
            assertEquals(0, afterPaused.consecutiveIgnored)
            assertNull(afterPaused.pausedUntilEpochDay)

            prefsRepo.update {
                it.copy(
                    reminderState =
                        ReminderState(
                            status = ReminderStatus.STOPPED,
                            consecutiveIgnored = 7,
                        ),
                )
            }
            addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(20_000L), 1L, 1L))
            val afterStopped = prefsRepo.getSnapshot().reminderState
            assertEquals(ReminderStatus.STOPPED, afterStopped.status)
            assertEquals(0, afterStopped.consecutiveIgnored)
        }
}

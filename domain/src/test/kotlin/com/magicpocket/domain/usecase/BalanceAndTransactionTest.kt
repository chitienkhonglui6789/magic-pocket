package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketMonthlySummary
import com.magicpocket.domain.model.ReminderState
import com.magicpocket.domain.model.ReminderStatus
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.testutil.DomainTestFixtures
import com.magicpocket.domain.testutil.FakePocketRepository
import com.magicpocket.domain.testutil.FakePreferencesRepository
import com.magicpocket.domain.testutil.FakeTransactionRepository
import com.magicpocket.domain.testutil.TestClock
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.YearMonth

class BalanceAndTransactionTest {
    private lateinit var clock: TestClock
    private lateinit var txnRepo: FakeTransactionRepository
    private lateinit var pocketRepo: FakePocketRepository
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
        prefsRepo = FakePreferencesRepository()

        pocketRepo.seed(
            listOf(
                DomainTestFixtures.cashPocket,
                DomainTestFixtures.bankPocket,
                DomainTestFixtures.archivedPocket,
            ),
        )

        addTransaction = AddTransaction(txnRepo, pocketRepo, prefsRepo, clock)
        updateTransaction = UpdateTransaction(txnRepo, pocketRepo, clock)
        deleteTransaction = DeleteTransaction(txnRepo)
        restoreDeletedTransaction = RestoreDeletedTransaction(txnRepo)
        reconcilePocketBalance = ReconcilePocketBalance(pocketRepo, addTransaction)
    }

    @Test
    fun `addTransaction updates pocket balances independently for expense income and adjustment`() =
        runTest {
            val expenseRes =
                addTransaction(
                    AddTransactionRequest(
                        type = TransactionType.EXPENSE,
                        amount = Money(150_000L),
                        pocketId = 1L,
                        note = "  Cơm trưa  ",
                    ),
                )
            assertTrue(expenseRes is AppResult.Success)
            assertEquals("Cơm trưa", (expenseRes as AppResult.Success).value.note)
            assertEquals(Money(850_000L), pocketRepo.getBalanceById(1L))
            assertEquals(Money(5_000_000L), pocketRepo.getBalanceById(2L))

            val incomeRes =
                addTransaction(
                    AddTransactionRequest(
                        type = TransactionType.INCOME,
                        amount = Money(2_000_000L),
                        pocketId = 2L,
                        note = "   ",
                    ),
                )
            assertTrue(incomeRes is AppResult.Success)
            assertNull((incomeRes as AppResult.Success).value.note)
            assertEquals(Money(7_000_000L), pocketRepo.getBalanceById(2L))

            val posAdjustment =
                addTransaction(
                    AddTransactionRequest(
                        type = TransactionType.ADJUSTMENT,
                        amount = Money(50_000L),
                        pocketId = 1L,
                        note = "Kiểm đếm",
                    ),
                )
            assertTrue(posAdjustment is AppResult.Success)
            assertEquals(Money(900_000L), pocketRepo.getBalanceById(1L))

            val negAdjustment =
                addTransaction(
                    AddTransactionRequest(
                        type = TransactionType.ADJUSTMENT,
                        amount = Money(-100_000L),
                        pocketId = 2L,
                    ),
                )
            assertTrue(negAdjustment is AppResult.Success)
            assertEquals(Money(6_900_000L), pocketRepo.getBalanceById(2L))

            val prefs = prefsRepo.getSnapshot()
            assertEquals(4, prefs.savedEntryCount)
            assertEquals(2L, prefs.lastSelectedPocketId)
        }

    @Test
    fun `addTransaction enforces amount note and pocket invariants`() =
        runTest {
            assertEquals(
                AppError.Validation(ValidationError.INVALID_AMOUNT),
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.EXPENSE, Money.ZERO, 1L),
                    ) as AppResult.Failure
                ).error,
            )
            assertEquals(
                AppError.Validation(ValidationError.INVALID_AMOUNT),
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.INCOME, Money(-5_000L), 1L),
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
                        ),
                    ) as AppResult.Failure
                ).error,
            )
            assertEquals(
                AppError.Validation(ValidationError.ZERO_ADJUSTMENT),
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.ADJUSTMENT, Money.ZERO, 1L),
                    ) as AppResult.Failure
                ).error,
            )
            assertEquals(
                AppError.Validation(ValidationError.INVALID_AMOUNT),
                (
                    addTransaction(
                        AddTransactionRequest(
                            TransactionType.ADJUSTMENT,
                            Money(-Money.MAX_AMOUNT.amountVnd - 1L),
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
                        note = "a".repeat(NoteNormalizer.MAX_NOTE_LENGTH + 1),
                    ),
                )
            assertEquals(AppError.Validation(ValidationError.INVALID_NOTE), (bad201 as AppResult.Failure).error)

            // Archived and missing pocket
            val archivedRes = addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(10_000L), 3L))
            assertEquals(AppError.Validation(ValidationError.ARCHIVED_POCKET), (archivedRes as AppResult.Failure).error)

            val missingRes = addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(10_000L), 999L))
            assertEquals(AppError.NotFound("Pocket"), (missingRes as AppResult.Failure).error)
        }

    @Test
    fun `reconcilePocketBalance creates positive and negative adjustments and rejects zero or archived`() =
        runTest {
            val missingRes = reconcilePocketBalance(pocketId = 999L, actualBalance = Money(1_000_000L))
            assertEquals(AppError.NotFound("Pocket"), (missingRes as AppResult.Failure).error)

            val archivedRes = reconcilePocketBalance(pocketId = 3L, actualBalance = Money(500_000L))
            assertEquals(AppError.Validation(ValidationError.ARCHIVED_POCKET), (archivedRes as AppResult.Failure).error)

            // Current cash balance = 1_000_000
            val zeroRes = reconcilePocketBalance(pocketId = 1L, actualBalance = Money(1_000_000L))
            assertEquals(AppError.Validation(ValidationError.ZERO_ADJUSTMENT), (zeroRes as AppResult.Failure).error)
            assertEquals(0, txnRepo.countAll())

            // Reconcile upward to 1_250_000 -> +250_000
            val upRes = reconcilePocketBalance(pocketId = 1L, actualBalance = Money(1_250_000L), note = "Kiểm đếm")
            assertTrue(upRes is AppResult.Success)
            val upTxn = (upRes as AppResult.Success).value
            assertEquals(TransactionType.ADJUSTMENT, upTxn.type)
            assertEquals(Money(250_000L), upTxn.amount)
            assertEquals(Money(1_250_000L), pocketRepo.getBalanceById(1L))

            // Reconcile downward to 900_000 -> -350_000
            val downRes = reconcilePocketBalance(pocketId = 1L, actualBalance = Money(900_000L))
            assertTrue(downRes is AppResult.Success)
            val downTxn = (downRes as AppResult.Success).value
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
                            pocketId = 1L,
                            note = "Ban đầu",
                        ),
                    ) as AppResult.Success
                ).value

            assertEquals(Money(900_000L), pocketRepo.getBalanceById(1L))

            clock.advanceMillis(60_000L)
            val updated =
                (
                    updateTransaction(
                        UpdateTransactionRequest(
                            id = added.id,
                            type = TransactionType.EXPENSE,
                            amount = Money(250_000L),
                            pocketId = 2L,
                            note = "Đã sửa",
                            occurredAtMillis = added.occurredAtMillis,
                        ),
                    ) as AppResult.Success
                ).value

            assertEquals(added.id, updated.id)
            assertEquals(added.createdAtMillis, updated.createdAtMillis)
            assertEquals(clock.nowMillis(), updated.updatedAtMillis)
            assertEquals(Money(1_000_000L), pocketRepo.getBalanceById(1L))
            assertEquals(Money(4_750_000L), pocketRepo.getBalanceById(2L))

            // Moving to archived pocket is rejected
            val moveToArchived =
                updateTransaction(
                    UpdateTransactionRequest(
                        id = updated.id,
                        type = TransactionType.EXPENSE,
                        amount = Money(250_000L),
                        pocketId = 3L,
                        note = "Ví cũ",
                        occurredAtMillis = added.occurredAtMillis,
                    ),
                )
            assertEquals(
                AppError.Validation(ValidationError.ARCHIVED_POCKET),
                (moveToArchived as AppResult.Failure).error,
            )

            // Updating non-existent transaction fails with NotFound
            val missingUpdate =
                updateTransaction(
                    UpdateTransactionRequest(
                        id = 999L,
                        type = TransactionType.EXPENSE,
                        amount = Money(10_000L),
                        pocketId = 1L,
                        occurredAtMillis = added.occurredAtMillis,
                    ),
                )
            assertEquals(AppError.NotFound("Transaction"), (missingUpdate as AppResult.Failure).error)

            val deleted = (deleteTransaction(updated.id) as AppResult.Success).value
            assertEquals(updated, deleted)
            assertNull(txnRepo.getById(updated.id))
            assertEquals(Money(5_000_000L), pocketRepo.getBalanceById(2L))

            val missingDelete = deleteTransaction(updated.id)
            assertEquals(AppError.NotFound("Transaction"), (missingDelete as AppResult.Failure).error)

            val restored = (restoreDeletedTransaction(deleted) as AppResult.Success).value
            assertEquals(deleted.id, restored.id)
            assertEquals(deleted.createdAtMillis, restored.createdAtMillis)
            assertEquals(deleted.updatedAtMillis, restored.updatedAtMillis)
            assertEquals(Money(4_750_000L), pocketRepo.getBalanceById(2L))
        }

    @Test
    fun `pocket monthly summaries and period queries isolate pockets and exclude adjustments`() =
        runTest {
            val (monthStart, monthEnd) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 3), clock.zoneId())
            addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(120_000L), 1L, "Ăn sáng"))
            addTransaction(AddTransactionRequest(TransactionType.INCOME, Money(500_000L), 1L, "Thưởng"))
            reconcilePocketBalance(pocketId = 1L, actualBalance = Money(1_500_000L), note = "Chỉnh số dư")
            addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(300_000L), 2L, "Mua đồ"))

            val cashTxns = txnRepo.observeByPocketAndPeriod(1L, monthStart, monthEnd).first()
            assertEquals(3, cashTxns.size)
            assertTrue(cashTxns.all { it.pocketId == 1L })

            val summaries = txnRepo.observePocketMonthlySummaries(monthStart, monthEnd).first()
            assertEquals(
                listOf(
                    PocketMonthlySummary(pocketId = 2L, incomeTotal = Money.ZERO, expenseTotal = Money(300_000L)),
                    PocketMonthlySummary(pocketId = 1L, incomeTotal = Money(500_000L), expenseTotal = Money(120_000L)),
                ).toSet(),
                summaries.toSet(),
            )

            val cashSummary = txnRepo.observePocketMonthlySummary(1L, monthStart, monthEnd).first()
            assertEquals(
                PocketMonthlySummary(pocketId = 1L, incomeTotal = Money(500_000L), expenseTotal = Money(120_000L)),
                cashSummary,
            )
            // Pocket with no income/expense returns zero summary
            val archivedSummary = txnRepo.observePocketMonthlySummary(3L, monthStart, monthEnd).first()
            assertEquals(
                PocketMonthlySummary(pocketId = 3L, incomeTotal = Money.ZERO, expenseTotal = Money.ZERO),
                archivedSummary,
            )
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
            addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(20_000L), 1L))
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
            addTransaction(AddTransactionRequest(TransactionType.EXPENSE, Money(20_000L), 1L))
            val afterStopped = prefsRepo.getSnapshot().reminderState
            assertEquals(ReminderStatus.STOPPED, afterStopped.status)
            assertEquals(0, afterStopped.consecutiveIgnored)
        }

    @Test
    fun `domainValidator enforces pocket name note and amount rules`() {
        assertNull(DomainValidator.validateName("   "))
        assertNull(DomainValidator.validateName("a".repeat(DomainValidator.MAX_NAME_LENGTH + 1)))
        assertEquals("Ví chính", DomainValidator.validateName("  Ví chính  "))
        assertEquals(
            "a".repeat(DomainValidator.MAX_NAME_LENGTH),
            DomainValidator.validateName("a".repeat(DomainValidator.MAX_NAME_LENGTH)),
        )

        assertEquals(
            AppError.Validation(ValidationError.INVALID_NAME),
            DomainValidator.validatePocket(DomainTestFixtures.cashPocket.copy(name = "  ")),
        )
        assertEquals(
            AppError.Validation(ValidationError.INVALID_AMOUNT),
            DomainValidator.validatePocket(
                DomainTestFixtures.cashPocket.copy(initialBalance = Money(Money.MAX_AMOUNT.amountVnd + 1L)),
            ),
        )
        assertEquals(
            AppError.Validation(ValidationError.INVALID_AMOUNT),
            DomainValidator.validatePocket(
                DomainTestFixtures.cashPocket.copy(initialBalance = Money(-Money.MAX_AMOUNT.amountVnd - 1L)),
            ),
        )
        assertNull(
            DomainValidator.validatePocket(
                DomainTestFixtures.cashPocket.copy(initialBalance = Money(-Money.MAX_AMOUNT.amountVnd)),
            ),
        )

        assertEquals(null to null, DomainValidator.sanitizeAndValidateNote("   "))
        assertEquals("ghi chú" to null, DomainValidator.sanitizeAndValidateNote("  ghi chú  "))
        assertEquals(
            null to AppError.Validation(ValidationError.INVALID_NOTE),
            DomainValidator.sanitizeAndValidateNote("a".repeat(NoteNormalizer.MAX_NOTE_LENGTH + 1)),
        )

        assertNull(DomainValidator.validateAmount(TransactionType.EXPENSE, Money(1L)))
        assertNull(DomainValidator.validateAmount(TransactionType.INCOME, Money.MAX_AMOUNT))
        assertEquals(
            AppError.Validation(ValidationError.INVALID_AMOUNT),
            DomainValidator.validateAmount(TransactionType.EXPENSE, Money.ZERO),
        )
        assertEquals(
            AppError.Validation(ValidationError.ZERO_ADJUSTMENT),
            DomainValidator.validateAmount(TransactionType.ADJUSTMENT, Money.ZERO),
        )
        assertNull(DomainValidator.validateAmount(TransactionType.ADJUSTMENT, Money(-1L)))
        assertNull(DomainValidator.validateAmount(TransactionType.ADJUSTMENT, Money.MAX_AMOUNT))
        assertNull(DomainValidator.validateAmount(TransactionType.ADJUSTMENT, -Money.MAX_AMOUNT))
    }
}

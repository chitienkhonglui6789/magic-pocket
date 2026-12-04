package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.logic.ReminderPolicy
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds

data class AddTransactionRequest(
    val type: TransactionType,
    val amount: Money,
    val categoryId: Long?,
    val pocketId: Long,
    val toPocketId: Long? = null,
    val note: String? = null,
    val occurredAtMillis: Long? = null,
)

data class AddTransactionResult(
    val transaction: Transaction,
    val crossedBudgetThreshold: Int?,
)

class AddTransaction(
    private val transactionRepository: TransactionRepository,
    private val pocketRepository: PocketRepository,
    private val categoryRepository: CategoryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(request: AddTransactionRequest): AppResult<AddTransactionResult> {
        DomainValidator.validateAmount(request.type, request.amount)?.let {
            return AppResult.Failure(it)
        }

        val (sanitizedNote, noteError) = DomainValidator.sanitizeAndValidateNote(request.note)
        if (noteError != null) return AppResult.Failure(noteError)

        val pocket =
            pocketRepository.getById(request.pocketId)
                ?: return AppResult.Failure(AppError.NotFound("Pocket"))
        if (pocket.isArchived) {
            return AppResult.Failure(AppError.Validation(ValidationError.ARCHIVED_POCKET))
        }

        val resolvedToPocketId: Long?
        if (request.type == TransactionType.TRANSFER) {
            val targetId = request.toPocketId
            if (targetId == null || targetId == request.pocketId) {
                return AppResult.Failure(AppError.Validation(ValidationError.SAME_POCKET_TRANSFER))
            }
            val toPocket =
                pocketRepository.getById(targetId)
                    ?: return AppResult.Failure(AppError.NotFound("Pocket"))
            if (toPocket.isArchived) {
                return AppResult.Failure(AppError.Validation(ValidationError.ARCHIVED_POCKET))
            }
            resolvedToPocketId = targetId
        } else {
            if (request.toPocketId != null) {
                return AppResult.Failure(AppError.Validation(ValidationError.SAME_POCKET_TRANSFER))
            }
            resolvedToPocketId = null
        }

        val category = request.categoryId?.let { categoryRepository.getById(it) }
        DomainValidator
            .validateCategoryForType(
                type = request.type,
                categoryId = request.categoryId,
                category = category,
                allowExistingHidden = false,
            )?.let { return AppResult.Failure(it) }

        val now = clock.nowMillis()
        val occurredAt = request.occurredAtMillis ?: now
        val toInsert =
            Transaction(
                id = 0L,
                type = request.type,
                amount = request.amount,
                categoryId = request.categoryId,
                pocketId = request.pocketId,
                toPocketId = resolvedToPocketId,
                note = sanitizedNote,
                occurredAtMillis = occurredAt,
                createdAtMillis = now,
                updatedAtMillis = now,
            )

        val inserted =
            when (val result = transactionRepository.insert(toInsert, preserveId = false)) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> return result
            }

        val prefs = preferencesRepository.getSnapshot()
        val zoneId = clock.zoneId()
        val currentMonth = TimeBounds.yearMonthOf(now, zoneId)
        val txnMonth = TimeBounds.yearMonthOf(inserted.occurredAtMillis, zoneId)
        var crossedThreshold: Int? = null

        val monthExpense =
            if (inserted.type == TransactionType.EXPENSE &&
                prefs.monthlyBudget != null &&
                txnMonth == currentMonth
            ) {
                val (start, end) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
                transactionRepository.getPeriodTotals(start, end).expense
            } else {
                null
            }

        preferencesRepository.update { current ->
            val updatedReminder = ReminderPolicy.onUserAction(current.reminderState)
            val evaluation =
                if (monthExpense != null) {
                    BudgetEvaluator.evaluateThresholds(
                        budget = current.monthlyBudget,
                        monthExpense = monthExpense,
                        monthKey = BudgetEvaluator.monthKey(currentMonth),
                        currentAlerted = current.budgetAlerted,
                        allowNotify = true,
                    )
                } else {
                    null
                }
            if (evaluation != null) {
                crossedThreshold = evaluation.crossedThreshold
            }
            current.copy(
                savedEntryCount = current.savedEntryCount + 1,
                lastSelectedPocketId = inserted.pocketId,
                reminderState = updatedReminder,
                budgetAlerted = evaluation?.updatedAlerted ?: current.budgetAlerted,
            )
        }

        return AppResult.Success(
            AddTransactionResult(
                transaction = inserted,
                crossedBudgetThreshold = crossedThreshold,
            ),
        )
    }
}

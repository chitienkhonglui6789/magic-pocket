package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.logic.DomainValidator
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

data class UpdateTransactionRequest(
    val id: Long,
    val type: TransactionType,
    val amount: Money,
    val categoryId: Long?,
    val pocketId: Long,
    val toPocketId: Long? = null,
    val note: String? = null,
    val occurredAtMillis: Long,
)

data class UpdateTransactionResult(
    val transaction: Transaction,
    val crossedBudgetThreshold: Int?,
)

class UpdateTransaction(
    private val transactionRepository: TransactionRepository,
    private val pocketRepository: PocketRepository,
    private val categoryRepository: CategoryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(request: UpdateTransactionRequest): AppResult<UpdateTransactionResult> {
        val existing =
            transactionRepository.getById(request.id)
                ?: return AppResult.Failure(AppError.NotFound("Transaction"))

        DomainValidator.validateAmount(request.type, request.amount)?.let {
            return AppResult.Failure(it)
        }

        val (sanitizedNote, noteError) = DomainValidator.sanitizeAndValidateNote(request.note)
        if (noteError != null) return AppResult.Failure(noteError)

        val pocket =
            pocketRepository.getById(request.pocketId)
                ?: return AppResult.Failure(AppError.NotFound("Pocket"))
        if (pocket.isArchived && pocket.id != existing.pocketId) {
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
            if (toPocket.isArchived && toPocket.id != existing.toPocketId) {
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
                allowExistingHidden = request.categoryId == existing.categoryId,
            )?.let { return AppResult.Failure(it) }

        val now = clock.nowMillis()
        val updatedEntity =
            existing.copy(
                type = request.type,
                amount = request.amount,
                categoryId = request.categoryId,
                pocketId = request.pocketId,
                toPocketId = resolvedToPocketId,
                note = sanitizedNote,
                occurredAtMillis = request.occurredAtMillis,
                updatedAtMillis = now,
            )

        val updated =
            when (val result = transactionRepository.update(updatedEntity)) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> return result
            }

        val prefs = preferencesRepository.getSnapshot()
        var crossedThreshold: Int? = null
        if (prefs.monthlyBudget != null) {
            val zoneId = clock.zoneId()
            val currentMonth = TimeBounds.yearMonthOf(now, zoneId)
            val (start, end) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
            val monthExpense = transactionRepository.getPeriodTotals(start, end).expense
            val allowNotify =
                updated.type == TransactionType.EXPENSE &&
                    TimeBounds.yearMonthOf(updated.occurredAtMillis, zoneId) == currentMonth
            preferencesRepository.update { current ->
                val evaluation =
                    BudgetEvaluator.evaluateThresholds(
                        budget = current.monthlyBudget,
                        monthExpense = monthExpense,
                        monthKey = BudgetEvaluator.monthKey(currentMonth),
                        currentAlerted = current.budgetAlerted,
                        allowNotify = allowNotify,
                    )
                crossedThreshold = evaluation.crossedThreshold
                current.copy(budgetAlerted = evaluation.updatedAlerted)
            }
        }

        return AppResult.Success(
            UpdateTransactionResult(
                transaction = updated,
                crossedBudgetThreshold = crossedThreshold,
            ),
        )
    }
}

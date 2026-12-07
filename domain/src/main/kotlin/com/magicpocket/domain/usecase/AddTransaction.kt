package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.logic.ReminderPolicy
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock

data class AddTransactionRequest(
    val type: TransactionType,
    val amount: Money,
    val pocketId: Long,
    val note: String? = null,
    val occurredAtMillis: Long? = null,
)

class AddTransaction(
    private val transactionRepository: TransactionRepository,
    private val pocketRepository: PocketRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(request: AddTransactionRequest): AppResult<Transaction> {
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

        val now = clock.nowMillis()
        val occurredAt = request.occurredAtMillis ?: now
        val toInsert =
            Transaction(
                id = 0L,
                type = request.type,
                amount = request.amount,
                pocketId = request.pocketId,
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

        preferencesRepository.update { current ->
            current.copy(
                savedEntryCount = current.savedEntryCount + 1,
                lastSelectedPocketId = inserted.pocketId,
                reminderState = ReminderPolicy.onUserAction(current.reminderState),
            )
        }

        return AppResult.Success(inserted)
    }
}

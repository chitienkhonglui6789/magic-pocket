package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock

data class UpdateTransactionRequest(
    val id: Long,
    val type: TransactionType,
    val amount: Money,
    val pocketId: Long,
    val note: String? = null,
    val occurredAtMillis: Long,
)

class UpdateTransaction(
    private val transactionRepository: TransactionRepository,
    private val pocketRepository: PocketRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(request: UpdateTransactionRequest): AppResult<Transaction> {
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

        val now = clock.nowMillis()
        val updatedEntity =
            existing.copy(
                type = request.type,
                amount = request.amount,
                pocketId = request.pocketId,
                note = sanitizedNote,
                occurredAtMillis = request.occurredAtMillis,
                updatedAtMillis = now,
            )

        return transactionRepository.update(updatedEntity)
    }
}

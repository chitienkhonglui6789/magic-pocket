package com.magicpocket.domain.usecase

import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.repository.PocketRepository

class ReconcilePocketBalance(
    private val pocketRepository: PocketRepository,
    private val addTransaction: AddTransaction,
) {
    suspend operator fun invoke(
        pocketId: Long,
        actualBalance: Money,
        note: String? = null,
        occurredAtMillis: Long? = null,
    ): AppResult<AddTransactionResult> {
        val pocket =
            pocketRepository.getById(pocketId)
                ?: return AppResult.Failure(AppError.NotFound("Pocket"))
        if (pocket.isArchived) {
            return AppResult.Failure(AppError.Validation(ValidationError.ARCHIVED_POCKET))
        }

        val currentBalance =
            pocketRepository.getBalanceById(pocketId)
                ?: return AppResult.Failure(AppError.NotFound("Pocket"))

        val delta = actualBalance - currentBalance
        if (delta.isZero) {
            return AppResult.Failure(AppError.Validation(ValidationError.ZERO_ADJUSTMENT))
        }

        return addTransaction(
            AddTransactionRequest(
                type = TransactionType.ADJUSTMENT,
                amount = delta,
                categoryId = null,
                pocketId = pocketId,
                toPocketId = null,
                note = note,
                occurredAtMillis = occurredAtMillis,
            ),
        )
    }
}

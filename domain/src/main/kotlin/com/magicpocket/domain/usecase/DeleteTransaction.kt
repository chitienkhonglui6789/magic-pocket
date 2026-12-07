package com.magicpocket.domain.usecase

import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.repository.TransactionRepository

class DeleteTransaction(
    private val transactionRepository: TransactionRepository,
) {
    suspend operator fun invoke(transactionId: Long): AppResult<Transaction> {
        val existing =
            transactionRepository.getById(transactionId)
                ?: return AppResult.Failure(AppError.NotFound("Transaction"))

        return when (val result = transactionRepository.deleteById(transactionId)) {
            is AppResult.Success -> AppResult.Success(existing)
            is AppResult.Failure -> result
        }
    }
}

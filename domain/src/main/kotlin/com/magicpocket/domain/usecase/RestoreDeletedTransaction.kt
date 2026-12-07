package com.magicpocket.domain.usecase

import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.repository.TransactionRepository

class RestoreDeletedTransaction(
    private val transactionRepository: TransactionRepository,
) {
    suspend operator fun invoke(transaction: Transaction): AppResult<Transaction> =
        transactionRepository.insert(transaction, preserveId = true)
}

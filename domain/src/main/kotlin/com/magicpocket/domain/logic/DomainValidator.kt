package com.magicpocket.domain.logic

import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.parser.NoteNormalizer

object DomainValidator {
    const val MAX_NAME_LENGTH = 50

    fun validateName(rawName: String): String? {
        val trimmed = rawName.trim()
        return trimmed.takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }
    }

    fun validatePocket(pocket: Pocket): AppError.Validation? {
        if (validateName(pocket.name) == null) {
            return AppError.Validation(ValidationError.INVALID_NAME)
        }
        val max = Money.MAX_AMOUNT.amountVnd
        if (pocket.initialBalance.amountVnd !in -max..max) {
            return AppError.Validation(ValidationError.INVALID_AMOUNT)
        }
        return null
    }

    fun validateCategory(category: Category): AppError.Validation? {
        if (validateName(category.name) == null) {
            return AppError.Validation(ValidationError.INVALID_NAME)
        }
        return null
    }

    fun sanitizeAndValidateNote(rawNote: String?): Pair<String?, AppError.Validation?> {
        val trimmed = NoteNormalizer.trimToNull(rawNote) ?: return null to null
        if (trimmed.length > NoteNormalizer.MAX_NOTE_LENGTH) {
            return null to AppError.Validation(ValidationError.INVALID_NOTE)
        }
        return trimmed to null
    }

    fun validateAmount(
        type: TransactionType,
        amount: Money,
    ): AppError.Validation? {
        val vnd = amount.amountVnd
        val max = Money.MAX_AMOUNT.amountVnd
        return when (type) {
            TransactionType.EXPENSE,
            TransactionType.INCOME,
            TransactionType.TRANSFER,
            -> {
                if (vnd in 1L..max) null else AppError.Validation(ValidationError.INVALID_AMOUNT)
            }

            TransactionType.ADJUSTMENT -> {
                when {
                    vnd == 0L -> AppError.Validation(ValidationError.ZERO_ADJUSTMENT)
                    vnd !in -max..max -> AppError.Validation(ValidationError.INVALID_AMOUNT)
                    else -> null
                }
            }
        }
    }

    fun validateCategoryForType(
        type: TransactionType,
        categoryId: Long?,
        category: Category?,
        allowExistingHidden: Boolean = false,
    ): AppError.Validation? {
        return when (type) {
            TransactionType.TRANSFER,
            TransactionType.ADJUSTMENT,
            -> {
                if (categoryId != null) {
                    AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY)
                } else {
                    null
                }
            }

            TransactionType.EXPENSE -> {
                if (categoryId == null) return null
                if (category == null || category.kind != CategoryKind.EXPENSE) {
                    return AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY)
                }
                if (category.isHidden && !allowExistingHidden) {
                    return AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY)
                }
                null
            }

            TransactionType.INCOME -> {
                if (categoryId == null) return null
                if (category == null || category.kind != CategoryKind.INCOME) {
                    return AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY)
                }
                if (category.isHidden && !allowExistingHidden) {
                    return AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY)
                }
                null
            }
        }
    }
}

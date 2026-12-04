package com.magicpocket.domain.model

sealed interface AppResult<out T> {
    data class Success<T>(
        val value: T,
    ) : AppResult<T>

    data class Failure(
        val error: AppError,
    ) : AppResult<Nothing>
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> =
    when (this) {
        is AppResult.Success -> AppResult.Success(transform(value))
        is AppResult.Failure -> this
    }

fun <T> AppResult<T>.getOrNull(): T? =
    when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> null
    }

fun <T> AppResult<T>.errorOrNull(): AppError? =
    when (this) {
        is AppResult.Success -> null
        is AppResult.Failure -> error
    }

sealed interface AppError {
    data class Validation(
        val code: ValidationError,
    ) : AppError

    data class NotFound(
        val entity: String,
    ) : AppError

    data class Conflict(
        val code: ConflictError,
    ) : AppError

    data class Database(
        val causeMessage: String,
    ) : AppError

    data class Backup(
        val code: BackupError,
    ) : AppError
}

enum class ValidationError {
    INVALID_AMOUNT,
    SAME_POCKET_TRANSFER,
    ARCHIVED_POCKET,
    HIDDEN_OR_INVALID_CATEGORY,
    INVALID_NOTE,
    INVALID_NAME,
    ZERO_ADJUSTMENT,
}

enum class ConflictError {
    POCKET_HAS_TRANSACTIONS,
    CATEGORY_HAS_TRANSACTIONS,
    CANNOT_ARCHIVE_LAST_POCKET,
}

enum class BackupError {
    INVALID_FORMAT,
    UNSUPPORTED_VERSION,
    SCHEMA_TOO_NEW,
    CHECKSUM_MISMATCH,
    BROKEN_REFERENCE,
    PASSWORD_REQUIRED,
    WRONG_PASSWORD,
    IO_ERROR,
}

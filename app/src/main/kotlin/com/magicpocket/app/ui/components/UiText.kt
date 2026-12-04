package com.magicpocket.app.ui.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import com.magicpocket.app.R
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.ValidationError

@Immutable
sealed interface UiText {
    data class DynamicString(
        val value: String,
    ) : UiText

    class StringResource(
        @param:StringRes val resId: Int,
        vararg val args: Any,
    ) : UiText {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is StringResource) return false
            return resId == other.resId && args.contentEquals(other.args)
        }

        override fun hashCode(): Int = 31 * resId + args.contentHashCode()
    }
}

@Composable
fun UiText.asString(): String =
    when (this) {
        is UiText.DynamicString -> value
        is UiText.StringResource -> stringResource(resId, *args)
    }

fun UiText.asString(context: Context): String =
    when (this) {
        is UiText.DynamicString -> value
        is UiText.StringResource -> context.getString(resId, *args)
    }

fun AppError.toUiText(): UiText =
    when (this) {
        is AppError.Validation -> {
            when (code) {
                ValidationError.INVALID_AMOUNT -> UiText.StringResource(R.string.error_invalid_amount)
                ValidationError.SAME_POCKET_TRANSFER -> UiText.StringResource(R.string.error_same_pocket)
                ValidationError.ARCHIVED_POCKET -> UiText.StringResource(R.string.error_archived_pocket)
                ValidationError.HIDDEN_OR_INVALID_CATEGORY -> UiText.StringResource(R.string.error_invalid_category)
                ValidationError.INVALID_NOTE -> UiText.StringResource(R.string.error_invalid_note)
                ValidationError.INVALID_NAME -> UiText.StringResource(R.string.error_invalid_name)
                ValidationError.ZERO_ADJUSTMENT -> UiText.StringResource(R.string.error_zero_adjustment)
            }
        }

        is AppError.Conflict -> {
            when (code) {
                ConflictError.POCKET_HAS_TRANSACTIONS -> UiText.StringResource(R.string.error_pocket_has_txns)
                ConflictError.CATEGORY_HAS_TRANSACTIONS -> UiText.StringResource(R.string.error_category_has_txns)
                ConflictError.CANNOT_ARCHIVE_LAST_POCKET -> UiText.StringResource(R.string.error_last_pocket)
            }
        }

        is AppError.NotFound -> {
            UiText.StringResource(R.string.error_not_found)
        }

        is AppError.Database, is AppError.Backup -> {
            UiText.StringResource(R.string.error_generic_db)
        }
    }

package com.magicpocket.app.feature.pockets

import androidx.compose.runtime.Immutable
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import java.time.YearMonth

@Immutable
data class PocketDetailDayGroup(
    val epochDay: Long,
    val dateLabel: UiText,
    val dayNetTotal: Money?,
    val transactions: List<PocketDetailTransactionItem>,
)

@Immutable
data class PocketDetailTransactionItem(
    val transaction: Transaction,
    val timeLabel: String,
    val subtitle: String,
)

@Immutable
data class PocketDetailUiState(
    val pocket: PocketWithBalance? = null,
    val selectedMonth: YearMonth = YearMonth.of(2026, 1),
    val canGoNextMonth: Boolean = false,
    val monthlyIncome: Money = Money.ZERO,
    val monthlyExpense: Money = Money.ZERO,
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val dayGroups: List<PocketDetailDayGroup> = emptyList(),
    val canLoadMore: Boolean = false,
    val hasTransactions: Boolean = true,
    val activePocketCount: Int = 1,
    val showEditorDialog: Boolean = false,
    val showAdjustDialog: Boolean = false,
) {
    val canArchive: Boolean
        get() = pocket != null && !pocket.pocket.isArchived && activePocketCount > 1

    val canDelete: Boolean
        get() = pocket != null && !hasTransactions && (pocket.pocket.isArchived || activePocketCount > 1)
}

sealed interface PocketDetailEvent {
    data object PreviousMonth : PocketDetailEvent

    data object NextMonth : PocketDetailEvent

    data class SearchQueryChanged(
        val query: String,
    ) : PocketDetailEvent

    data class SelectTypeFilter(
        val type: TransactionType?,
    ) : PocketDetailEvent

    data object LoadMore : PocketDetailEvent

    data class TapTransaction(
        val transaction: Transaction,
    ) : PocketDetailEvent

    data class RepeatTransaction(
        val transaction: Transaction,
    ) : PocketDetailEvent

    data class DeleteTransaction(
        val transaction: Transaction,
    ) : PocketDetailEvent

    data object UndoDelete : PocketDetailEvent

    data object OpenAdjustDialog : PocketDetailEvent

    data object CloseAdjustDialog : PocketDetailEvent

    data class ConfirmAdjustBalance(
        val actualBalanceVnd: Long,
        val note: String?,
    ) : PocketDetailEvent

    data class UndoAdjustBalance(
        val adjustmentTransaction: Transaction,
    ) : PocketDetailEvent

    data object OpenEditDialog : PocketDetailEvent

    data object CloseEditDialog : PocketDetailEvent

    data class SavePocket(
        val name: String,
        val kind: PocketKind,
        val initialBalanceVnd: Long,
    ) : PocketDetailEvent

    data object ArchivePocket : PocketDetailEvent

    data object UnarchivePocket : PocketDetailEvent

    data object DeletePocket : PocketDetailEvent
}

sealed interface PocketDetailEffect {
    data class NavigateToEdit(
        val transactionId: Long,
    ) : PocketDetailEffect

    data class NavigateToRepeat(
        val transactionId: Long,
    ) : PocketDetailEffect

    data object NavigateBack : PocketDetailEffect

    data object ShowDeletedUndoSnackbar : PocketDetailEffect

    data class ShowAdjustmentUndoSnackbar(
        val transaction: Transaction,
    ) : PocketDetailEffect

    data class ShowMessage(
        val message: UiText,
    ) : PocketDetailEffect
}

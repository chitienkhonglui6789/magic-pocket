package com.magicpocket.app.feature.history

import androidx.compose.runtime.Immutable
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.DayMark
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType

@Immutable
data class HistoryRouteArgs(
    val categoryId: Long? = null,
    val uncategorizedOnly: Boolean = false,
    val startMillis: Long? = null,
    val endMillis: Long? = null,
    val sortByAmountDesc: Boolean = false,
)

enum class DateRangePreset {
    ALL,
    THIS_MONTH,
    LAST_MONTH,
    LAST_7_DAYS,
    LAST_30_DAYS,
    CUSTOM,
}

@Immutable
data class HistoryDayGroup(
    val epochDay: Long,
    val dateLabel: UiText,
    val dayExpenseTotal: Money,
    val hasNoSpendMark: Boolean,
    val transactions: List<HistoryTransactionItem>,
)

@Immutable
data class HistoryTransactionItem(
    val transaction: Transaction,
    val category: Category?,
    val pocketName: String,
    val toPocketName: String?,
    val timeLabel: String,
    val subtitle: String = "",
)

@Immutable
data class BulkCategorizePrompt(
    val targetIds: List<Long>,
    val categoryId: Long,
    val notePreview: String,
    val totalCount: Int,
)

@Immutable
data class QuickCategorizeState(
    val currentTransaction: Transaction? = null,
    val currentPocketName: String = "",
    val currentDateLabel: UiText? = null,
    val categoriesForCurrent: List<Category> = emptyList(),
    val currentIndex: Int = 0,
    val totalPendingCount: Int = 0,
    val canUndo: Boolean = false,
    val bulkPrompt: BulkCategorizePrompt? = null,
)

@Immutable
data class HistoryUiState(
    val filter: TransactionFilter = TransactionFilter(),
    val datePreset: DateRangePreset = DateRangePreset.ALL,
    val dayGroups: List<HistoryDayGroup> = emptyList(),
    val uncategorizedCount: Int = 0,
    val pockets: List<PocketWithBalance> = emptyList(),
    val categories: List<Category> = emptyList(),
    val canLoadMore: Boolean = false,
    val showFilterSheet: Boolean = false,
    val showQuickCategorizeSheet: Boolean = false,
    val quickCategorize: QuickCategorizeState = QuickCategorizeState(),
    val hasAnyFilterActive: Boolean = false,
    val sortByAmountDesc: Boolean = false,
)

sealed interface HistoryEvent {
    data class SearchQueryChanged(
        val query: String,
    ) : HistoryEvent

    data class ApplyFilter(
        val filter: TransactionFilter,
        val preset: DateRangePreset,
    ) : HistoryEvent

    data object ResetFilter : HistoryEvent

    data object OpenFilterSheet : HistoryEvent

    data object CloseFilterSheet : HistoryEvent

    data object LoadMore : HistoryEvent

    data class DeleteTransaction(
        val transaction: Transaction,
    ) : HistoryEvent

    data object UndoDelete : HistoryEvent

    data class TapTransaction(
        val transaction: Transaction,
    ) : HistoryEvent

    data class RepeatTransaction(
        val transaction: Transaction,
    ) : HistoryEvent

    data object OpenQuickCategorize : HistoryEvent

    data object CloseQuickCategorize : HistoryEvent

    data class AssignQuickCategory(
        val categoryId: Long,
    ) : HistoryEvent

    data object SkipQuickCategorize : HistoryEvent

    data object UndoQuickCategorize : HistoryEvent

    data object ConfirmBulkCategorize : HistoryEvent

    data object DismissBulkCategorize : HistoryEvent
}

sealed interface HistoryEffect {
    data class NavigateToEdit(
        val transactionId: Long,
    ) : HistoryEffect

    data class NavigateToRepeat(
        val transactionId: Long,
    ) : HistoryEffect

    data object ShowDeletedUndoSnackbar : HistoryEffect

    data class ShowMessage(
        val message: UiText,
    ) : HistoryEffect
}

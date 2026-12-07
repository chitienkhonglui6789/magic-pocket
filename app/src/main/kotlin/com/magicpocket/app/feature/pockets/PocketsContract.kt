package com.magicpocket.app.feature.pockets

import androidx.compose.runtime.Immutable
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import java.time.YearMonth

@Immutable
data class PocketListItem(
    val item: PocketWithBalance,
    val monthlyIncome: Money = Money.ZERO,
    val monthlyExpense: Money = Money.ZERO,
)

@Immutable
data class PocketsUiState(
    val selectedMonth: YearMonth = YearMonth.of(2026, 1),
    val canGoNextMonth: Boolean = false,
    val totalBalance: Money = Money.ZERO,
    val activePockets: List<PocketListItem> = emptyList(),
    val archivedPockets: List<PocketWithBalance> = emptyList(),
    val isArchivedExpanded: Boolean = false,
    val hasTransactionsByPocketId: Map<Long, Boolean> = emptyMap(),
    val showEditorDialog: Boolean = false,
    val editingPocket: Pocket? = null,
    val adjustingPocket: PocketWithBalance? = null,
)

sealed interface PocketsEvent {
    data object PreviousMonth : PocketsEvent

    data object NextMonth : PocketsEvent

    data object ToggleArchivedExpanded : PocketsEvent

    data object OpenAddDialog : PocketsEvent

    data class OpenEditDialog(
        val pocket: Pocket,
    ) : PocketsEvent

    data object CloseEditorDialog : PocketsEvent

    data class SavePocket(
        val name: String,
        val kind: PocketKind,
        val initialBalanceVnd: Long,
    ) : PocketsEvent

    data class MovePocketUp(
        val pocketId: Long,
    ) : PocketsEvent

    data class MovePocketDown(
        val pocketId: Long,
    ) : PocketsEvent

    data class ArchivePocket(
        val pocketId: Long,
    ) : PocketsEvent

    data class UnarchivePocket(
        val pocket: Pocket,
    ) : PocketsEvent

    data class DeletePocket(
        val pocketId: Long,
    ) : PocketsEvent

    data class OpenAdjustDialog(
        val item: PocketWithBalance,
    ) : PocketsEvent

    data object CloseAdjustDialog : PocketsEvent

    data class ConfirmAdjustBalance(
        val pocketId: Long,
        val actualBalanceVnd: Long,
        val note: String?,
    ) : PocketsEvent

    data class UndoAdjustBalance(
        val adjustmentTransaction: Transaction,
    ) : PocketsEvent
}

sealed interface PocketsEffect {
    data class ShowMessage(
        val message: UiText,
    ) : PocketsEffect

    data class ShowAdjustmentUndoSnackbar(
        val transaction: Transaction,
    ) : PocketsEffect
}

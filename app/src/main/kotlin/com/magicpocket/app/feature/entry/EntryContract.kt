package com.magicpocket.app.feature.entry

import androidx.compose.runtime.Immutable
import com.magicpocket.app.ui.components.LastSavedDisplay
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.KeypadToken
import java.time.LocalDate

@Immutable
data class EntryRouteArgs(
    val type: String? = null,
    val amountVnd: Long? = null,
    val pocketId: Long? = null,
    val dateEpochDay: Long? = null,
    val note: String? = null,
    val editTransactionId: Long? = null,
    val repeatTransactionId: Long? = null,
)

@Immutable
data class EntryUiState(
    val isEditMode: Boolean = false,
    val editingTransactionId: Long? = null,
    val selectedType: TransactionType? = null,
    val rawAmount: String = "",
    val unit: AmountUnit = AmountUnit.K,
    val parseResult: AmountParseResult = AmountParseResult.Empty,
    val selectedPocketId: Long? = null,
    val selectedDate: LocalDate = LocalDate.now(),
    val todayDate: LocalDate = LocalDate.now(),
    val note: String = "",
    val activePockets: List<PocketWithBalance> = emptyList(),
    val recentNotes: List<String> = emptyList(),
    val lastSavedDisplay: LastSavedDisplay = LastSavedDisplay.EmptyToday,
    val postSaveSubline: UiText? = null,
    val showFirstRunPlaceholder: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: UiText? = null,
    val soundOnSave: Boolean = false,
    val isQuickAddLockedMode: Boolean = false,
    val saveSuccessNonce: Int = 0,
    val lastSavedAnimationText: String? = null,
    val showDateChips: Boolean = false,
    val showPocketSheet: Boolean = false,
    val showNoteSheet: Boolean = false,
    val archivedEditingPocket: PocketWithBalance? = null,
) {
    val selectedPocket: PocketWithBalance?
        get() =
            activePockets.firstOrNull { it.pocket.id == selectedPocketId }
                ?: archivedEditingPocket?.takeIf { it.pocket.id == selectedPocketId }

    val canSave: Boolean
        get() =
            !isSaving &&
                (selectedType == TransactionType.EXPENSE || selectedType == TransactionType.INCOME) &&
                parseResult is AmountParseResult.Valid &&
                selectedPocketId != null
}

sealed interface EntryEvent {
    data class SelectType(
        val type: TransactionType,
    ) : EntryEvent

    data class OnKeypadToken(
        val token: KeypadToken,
    ) : EntryEvent

    data object ToggleUnit : EntryEvent

    data class SelectDate(
        val date: LocalDate,
    ) : EntryEvent

    data object ToggleDateChips : EntryEvent

    data object OpenPocketSheet : EntryEvent

    data object ClosePocketSheet : EntryEvent

    data class SelectPocket(
        val pocketId: Long,
    ) : EntryEvent

    data object OpenNoteSheet : EntryEvent

    data object CloseNoteSheet : EntryEvent

    data class UpdateNote(
        val note: String,
    ) : EntryEvent

    data object Save : EntryEvent

    data object RetrySave : EntryEvent

    data class UndoLastTransaction(
        val transaction: Transaction,
    ) : EntryEvent

    data class EditLastTransaction(
        val transactionId: Long,
    ) : EntryEvent

    data object CancelEdit : EntryEvent
}

sealed interface EntryEffect {
    data class PlaySaveFeedback(
        val soundOnSave: Boolean,
    ) : EntryEffect

    data class ShowMessage(
        val message: UiText,
    ) : EntryEffect

    data object NavigateBackAfterEdit : EntryEffect

    data class NavigateToEditTransaction(
        val transactionId: Long,
    ) : EntryEffect
}

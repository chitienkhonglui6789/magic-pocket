package com.magicpocket.app.feature.settings

import com.magicpocket.app.ui.components.UiText
import com.magicpocket.data.backup.EncryptedBackupEnvelopeV1
import com.magicpocket.data.backup.PreparedRestore
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppErrorLogEntry
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind

enum class CsvExportPeriod {
    ALL,
    THIS_MONTH,
    LAST_MONTH,
    LAST_90_DAYS,
}

data class SettingsUiState(
    val preferences: AppPreferences = AppPreferences(),
    val appVersion: String = "",
    val adaptiveReminderMinuteOfDay: Int? = null,
    val categories: List<Category> = emptyList(),
    val categoryTransactionCounts: Map<Long, Int> = emptyMap(),
    val pendingRestore: PreparedRestore? = null,
    val pendingEncryptedRestore: EncryptedBackupEnvelopeV1? = null,
    val encryptedRestoreError: UiText? = null,
    val isBackupBusy: Boolean = false,
    val errorLogs: List<AppErrorLogEntry> = emptyList(),
    val isDogfoodAvailable: Boolean = false,
)

sealed interface SettingsEvent {
    data class SetUnit(
        val unit: AmountUnit,
    ) : SettingsEvent

    data class SaveBudget(
        val budgetVnd: Long?,
    ) : SettingsEvent

    data class SetCategorySuggestionEnabled(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SetHapticsEnabled(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SetSoundOnSave(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SetReminderEnabled(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SetReminderTime(
        val minuteOfDay: Int,
    ) : SettingsEvent

    data object ApplyAdaptiveReminderTime : SettingsEvent

    data object DismissAdaptiveReminderSuggestion : SettingsEvent

    data class SetRecapEnabled(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SetRecapTime(
        val minuteOfDay: Int,
    ) : SettingsEvent

    data class SetBudgetAlertEnabled(
        val enabled: Boolean,
    ) : SettingsEvent

    data class SaveCategory(
        val editingCategory: Category?,
        val name: String,
        val iconKey: String,
        val colorIndex: Int,
        val kind: CategoryKind,
    ) : SettingsEvent

    data class ToggleCategoryHidden(
        val category: Category,
    ) : SettingsEvent

    data class MoveCategory(
        val categoryId: Long,
        val kind: CategoryKind,
        val moveUp: Boolean,
    ) : SettingsEvent

    data object SortCategoriesByUsage : SettingsEvent

    data class DeleteCategory(
        val targetId: Long,
        val replacementId: Long?,
    ) : SettingsEvent

    data class MergeCategory(
        val sourceId: Long,
        val targetId: Long,
    ) : SettingsEvent

    data object DismissPendingRestore : SettingsEvent

    data object ConfirmPendingRestore : SettingsEvent

    data class SubmitEncryptedRestorePassword(
        val password: String,
    ) : SettingsEvent

    data object DismissPendingEncryptedRestore : SettingsEvent

    data class SetLockEnabled(
        val enabled: Boolean,
    ) : SettingsEvent

    data class DisableLockWithPin(
        val pin: String,
    ) : SettingsEvent

    data class SavePin(
        val oldPin: String?,
        val newPin: String,
        val enableLock: Boolean,
    ) : SettingsEvent

    data class SetLockTimeout(
        val timeoutSec: Int,
    ) : SettingsEvent

    data class SetHideAmountsInNotifications(
        val hide: Boolean,
    ) : SettingsEvent

    data object ClearErrorLogs : SettingsEvent
}

sealed interface SettingsEffect {
    data class ShowMessage(
        val message: UiText,
    ) : SettingsEffect

    data object PinSaveFailedWrongOld : SettingsEffect

    data object PinSaved : SettingsEffect

    data object LockDisabled : SettingsEffect
}

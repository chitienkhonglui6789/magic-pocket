package com.magicpocket.app.feature.settings

import com.magicpocket.app.ui.components.UiText
import com.magicpocket.data.backup.EncryptedBackupEnvelopeV1
import com.magicpocket.data.backup.PreparedRestore
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppErrorLogEntry
import com.magicpocket.domain.model.AppPreferences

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

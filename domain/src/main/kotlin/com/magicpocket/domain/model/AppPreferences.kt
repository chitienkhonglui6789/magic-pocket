package com.magicpocket.domain.model

enum class AmountUnit {
    K,
    D,
}

enum class ReminderStatus {
    ACTIVE,
    PAUSED,
    STOPPED,
}

data class ReminderState(
    val status: ReminderStatus = ReminderStatus.ACTIVE,
    val consecutiveIgnored: Int = 0,
    val pausedUntilEpochDay: Long? = null,
    val lastNotifiedEpochDay: Long? = null,
)

data class AppErrorLogEntry(
    val id: String,
    val timestampMillis: Long,
    val tag: String,
    val errorCode: String,
    val exceptionName: String,
)

data class EntryDraft(
    val rawAmount: String,
    val type: TransactionType?,
    val pocketId: Long?,
    val note: String,
    val savedAtMillis: Long,
)

data class AppPreferences(
    val unit: AmountUnit = AmountUnit.K,
    val reminderEnabled: Boolean = false,
    val reminderMinuteOfDay: Int = 21 * 60,
    val reminderState: ReminderState = ReminderState(),
    val reminderStoppedNoticePending: Boolean = false,
    val soundOnSave: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val darkModeEnabled: Boolean = false,
    val lockEnabled: Boolean = false,
    val lockTimeoutSec: Int = 30,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val hideAmountsInNotificationsWhenLocked: Boolean = true,
    val lastBackupAtMillis: Long? = null,
    val installedAtMillis: Long = 0L,
    val savedEntryCount: Int = 0,
    val widgetPlaced: Boolean = false,
    val draft: EntryDraft? = null,
    val lastSelectedPocketId: Long? = null,
)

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
    val expression: String,
    val tab: TransactionType,
    val categoryId: Long?,
    val pocketId: Long?,
    val toPocketId: Long?,
    val note: String,
    val savedAtMillis: Long,
)

data class AppPreferences(
    val unit: AmountUnit = AmountUnit.K,
    val monthlyBudget: Money? = null,
    val reminderEnabled: Boolean = false,
    val reminderMinuteOfDay: Int = 21 * 60,
    val reminderState: ReminderState = ReminderState(),
    val reminderStoppedNoticePending: Boolean = false,
    val recapEnabled: Boolean = false,
    val recapMinuteOfDay: Int = 20 * 60,
    val recapIgnoredCount: Int = 0,
    val recapAutoStopped: Boolean = false,
    val recapStoppedNoticePending: Boolean = false,
    val lastRecapNotifiedEpochDay: Long? = null,
    val soundOnSave: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val lockEnabled: Boolean = false,
    val lockTimeoutSec: Int = 30,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val hideAmountsInNotificationsWhenLocked: Boolean = true,
    val budgetAlertEnabled: Boolean = true,
    val categorySuggestionEnabled: Boolean = true,
    val lastBackupAtMillis: Long? = null,
    val chipOrderComputedAtMillis: Long? = null,
    val chipOrderUserCustomized: Boolean = false,
    val installedAtMillis: Long = 0L,
    val savedEntryCount: Int = 0,
    val widgetTipDismissed: Boolean = false,
    val widgetPlaced: Boolean = false,
    val budgetAlerted: Map<String, Set<Int>> = emptyMap(),
    val insightsShown: Map<InsightType, Long> = emptyMap(),
    val draft: EntryDraft? = null,
    val lastSelectedPocketId: Long? = null,
)

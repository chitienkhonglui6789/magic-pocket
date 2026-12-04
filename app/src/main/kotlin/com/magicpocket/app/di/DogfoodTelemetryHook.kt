package com.magicpocket.app.di

enum class EntryLaunchSource(
    val wireValue: String,
) {
    APP("app"),
    WIDGET("widget"),
    SHORTCUT("shortcut"),
    TILE("tile"),
    REMINDER("reminder"),
    ;

    companion object {
        fun fromWire(raw: String?): EntryLaunchSource = entries.firstOrNull { it.wireValue == raw } ?: APP
    }
}

object DogfoodIntents {
    const val EXTRA_ENTRY_SOURCE = "com.magicpocket.app.EXTRA_ENTRY_SOURCE"
}

data class DogfoodStatsSnapshot(
    val recordedDaysCount: Int,
    val totalDaysObserved: Int,
    val recordedDaysPercent: Int,
    val averageTxnsPerDay: String,
    val uncategorizedCount: Int,
    val totalCategorizableCount: Int,
    val uncategorizedPercent: Int,
    val totalSavedCount: Int,
    val editedWithinOneMinuteCount: Int,
    val editedWithinOneMinutePercent: Int,
    val undoCount: Int,
    val appSourceCount: Int,
    val widgetSourceCount: Int,
    val shortcutSourceCount: Int,
    val tileSourceCount: Int,
    val reminderSourceCount: Int,
    val medianOpenToSaveMs: Long?,
    val averageOpenToSaveMs: Long?,
)

interface DogfoodTelemetryHook {
    val isAvailable: Boolean

    fun setActiveLaunchSource(source: EntryLaunchSource)

    fun onEntryScreenOpened()

    fun onTransactionSaved(
        isEdit: Boolean,
        originalCreatedAtMillis: Long?,
    )

    fun onUndoPerformed()

    suspend fun loadSnapshot(): DogfoodStatsSnapshot?

    suspend fun resetCounters()
}

object NoOpDogfoodTelemetryHook : DogfoodTelemetryHook {
    override val isAvailable: Boolean = false

    override fun setActiveLaunchSource(source: EntryLaunchSource) = Unit

    override fun onEntryScreenOpened() = Unit

    override fun onTransactionSaved(
        isEdit: Boolean,
        originalCreatedAtMillis: Long?,
    ) = Unit

    override fun onUndoPerformed() = Unit

    override suspend fun loadSnapshot(): DogfoodStatsSnapshot? = null

    override suspend fun resetCounters() = Unit
}

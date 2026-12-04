package com.magicpocket.app.dogfood

import android.content.Context
import android.content.SharedPreferences
import com.magicpocket.app.di.DogfoodStatsSnapshot
import com.magicpocket.app.di.DogfoodTelemetryHook
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

class DebugDogfoodTracker(
    context: Context,
    private val transactionRepository: TransactionRepository,
    private val dayMarkRepository: DayMarkRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val uptimeProvider: () -> Long = { android.os.SystemClock.elapsedRealtime() },
) : DogfoodTelemetryHook {
    override val isAvailable: Boolean = true

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var activeSource: EntryLaunchSource = EntryLaunchSource.APP

    @Volatile
    private var entryOpenedElapsedMs: Long? = null

    override fun setActiveLaunchSource(source: EntryLaunchSource) {
        activeSource = source
    }

    override fun onEntryScreenOpened() {
        entryOpenedElapsedMs = uptimeProvider()
    }

    override fun onTransactionSaved(
        isEdit: Boolean,
        originalCreatedAtMillis: Long?,
    ) {
        val nowMillis = clock.nowMillis()
        if (isEdit) {
            if (originalCreatedAtMillis != null &&
                (nowMillis - originalCreatedAtMillis) in 0L..ONE_MINUTE_MILLIS
            ) {
                val next = prefs.getInt(KEY_EDITED_WITHIN_1M, 0) + 1
                prefs.edit().putInt(KEY_EDITED_WITHIN_1M, next).apply()
            }
            return
        }

        val editor = prefs.edit()
        val nextSaved = prefs.getInt(KEY_TOTAL_SAVED, 0) + 1
        editor.putInt(KEY_TOTAL_SAVED, nextSaved)

        val sourceKey = sourceKey(activeSource)
        editor.putInt(sourceKey, prefs.getInt(sourceKey, 0) + 1)

        val openedAt = entryOpenedElapsedMs
        if (openedAt != null) {
            val durationMs = uptimeProvider() - openedAt
            if (durationMs in 1L..MAX_OPEN_TO_SAVE_MS) {
                val updatedSamples =
                    (readSamples() + durationMs).takeLast(MAX_SAMPLES)
                editor.putString(KEY_OPEN_TO_SAVE_SAMPLES, updatedSamples.joinToString(","))
            }
        }
        entryOpenedElapsedMs = uptimeProvider()
        editor.apply()
    }

    override fun onUndoPerformed() {
        val next = prefs.getInt(KEY_UNDO_COUNT, 0) + 1
        prefs.edit().putInt(KEY_UNDO_COUNT, next).apply()
    }

    override suspend fun loadSnapshot(): DogfoodStatsSnapshot =
        withContext(ioDispatcher) {
            val zoneId = clock.zoneId()
            val todayEpochDay = TimeBounds.todayEpochDay(clock)
            val appPrefs = preferencesRepository.getSnapshot()
            val txns = transactionRepository.getPeriodTransactions(0L, Long.MAX_VALUE)
            val dayMarks = dayMarkRepository.observeByRange(0L, todayEpochDay).first()

            val recordedDays = HashSet<Long>()
            var categorizableCount = 0
            var uncategorizedCount = 0
            var earliestDay = todayEpochDay

            for (tx in txns) {
                val txDay = TimeBounds.epochDayOf(tx.occurredAtMillis, zoneId)
                if (txDay < earliestDay) earliestDay = txDay
                if (tx.type != TransactionType.ADJUSTMENT) {
                    recordedDays += txDay
                }
                if (tx.type == TransactionType.EXPENSE || tx.type == TransactionType.INCOME) {
                    categorizableCount++
                    if (tx.categoryId == null) {
                        uncategorizedCount++
                    }
                }
            }
            for (mark in dayMarks) {
                recordedDays += mark.dateEpochDay
                if (mark.dateEpochDay < earliestDay) earliestDay = mark.dateEpochDay
            }

            if (appPrefs.installedAtMillis > 0L) {
                val installDay = TimeBounds.epochDayOf(appPrefs.installedAtMillis, zoneId)
                if (installDay < earliestDay) earliestDay = installDay
            }

            val totalDaysObserved = ((todayEpochDay - earliestDay) + 1L).coerceAtLeast(1L).toInt()
            val recordedDaysCount = recordedDays.size
            val recordedDaysPercent =
                ((recordedDaysCount.toDouble() / totalDaysObserved) * 100.0)
                    .roundToInt()
                    .coerceIn(0, 100)

            val avgTxns =
                String.format(
                    Locale.US,
                    "%.1f",
                    txns.size.toDouble() / totalDaysObserved.toDouble(),
                )
            val uncategorizedPercent =
                if (categorizableCount == 0) {
                    0
                } else {
                    ((uncategorizedCount.toDouble() / categorizableCount) * 100.0).roundToInt()
                }

            val totalSaved = prefs.getInt(KEY_TOTAL_SAVED, 0)
            val edited1m = prefs.getInt(KEY_EDITED_WITHIN_1M, 0)
            val edited1mPercent =
                if (totalSaved == 0) {
                    0
                } else {
                    ((edited1m.toDouble() / totalSaved) * 100.0).roundToInt().coerceIn(0, 100)
                }

            val samples = readSamples().sorted()
            val medianMs =
                if (samples.isEmpty()) {
                    null
                } else {
                    samples[samples.size / 2]
                }
            val averageMs =
                if (samples.isEmpty()) {
                    null
                } else {
                    samples.sum() / samples.size
                }

            DogfoodStatsSnapshot(
                recordedDaysCount = recordedDaysCount,
                totalDaysObserved = totalDaysObserved,
                recordedDaysPercent = recordedDaysPercent,
                averageTxnsPerDay = avgTxns,
                uncategorizedCount = uncategorizedCount,
                totalCategorizableCount = categorizableCount,
                uncategorizedPercent = uncategorizedPercent,
                totalSavedCount = totalSaved,
                editedWithinOneMinuteCount = edited1m,
                editedWithinOneMinutePercent = edited1mPercent,
                undoCount = prefs.getInt(KEY_UNDO_COUNT, 0),
                appSourceCount = prefs.getInt(KEY_SRC_APP, 0),
                widgetSourceCount = prefs.getInt(KEY_SRC_WIDGET, 0),
                shortcutSourceCount = prefs.getInt(KEY_SRC_SHORTCUT, 0),
                tileSourceCount = prefs.getInt(KEY_SRC_TILE, 0),
                reminderSourceCount = prefs.getInt(KEY_SRC_REMINDER, 0),
                medianOpenToSaveMs = medianMs,
                averageOpenToSaveMs = averageMs,
            )
        }

    override suspend fun resetCounters() {
        withContext(ioDispatcher) {
            prefs.edit().clear().commit()
        }
    }

    private fun readSamples(): List<Long> =
        prefs
            .getString(KEY_OPEN_TO_SAVE_SAMPLES, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }

    private fun sourceKey(source: EntryLaunchSource): String =
        when (source) {
            EntryLaunchSource.APP -> KEY_SRC_APP
            EntryLaunchSource.WIDGET -> KEY_SRC_WIDGET
            EntryLaunchSource.SHORTCUT -> KEY_SRC_SHORTCUT
            EntryLaunchSource.TILE -> KEY_SRC_TILE
            EntryLaunchSource.REMINDER -> KEY_SRC_REMINDER
        }

    companion object {
        private const val PREFS_NAME = "magic_pocket_debug_dogfood"
        private const val KEY_TOTAL_SAVED = "total_saved_count"
        private const val KEY_EDITED_WITHIN_1M = "edited_within_1m_count"
        private const val KEY_UNDO_COUNT = "undo_count"
        private const val KEY_SRC_APP = "source_app"
        private const val KEY_SRC_WIDGET = "source_widget"
        private const val KEY_SRC_SHORTCUT = "source_shortcut"
        private const val KEY_SRC_TILE = "source_tile"
        private const val KEY_SRC_REMINDER = "source_reminder"
        private const val KEY_OPEN_TO_SAVE_SAMPLES = "open_to_save_samples"
        private const val ONE_MINUTE_MILLIS = 60_000L
        private const val MAX_OPEN_TO_SAVE_MS = 120_000L
        private const val MAX_SAMPLES = 100
    }
}

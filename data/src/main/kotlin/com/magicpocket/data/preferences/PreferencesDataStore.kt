package com.magicpocket.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.EntryDraft
import com.magicpocket.domain.model.InsightType
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.ReminderState
import com.magicpocket.domain.model.ReminderStatus
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.repository.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.magicPocketPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "magic_pocket_prefs",
)

@Serializable
private data class EntryDraftDto(
    val expression: String = "",
    val tab: String = TransactionType.EXPENSE.name,
    val categoryId: Long? = null,
    val pocketId: Long? = null,
    val toPocketId: Long? = null,
    val note: String = "",
    val savedAtMillis: Long = 0L,
)

class PreferencesDataStore(
    private val dataStore: DataStore<Preferences>,
    private val logger: AppLogger? = null,
) : PreferencesRepository {
    constructor(context: Context, logger: AppLogger? = null) : this(
        dataStore = context.applicationContext.magicPocketPrefsDataStore,
        logger = logger,
    )

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val safeDataFlow: Flow<Preferences> =
        dataStore.data.catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }

    override fun observe(): Flow<AppPreferences> = safeDataFlow.map(::mapPreferences)

    override suspend fun getSnapshot(): AppPreferences = mapPreferences(safeDataFlow.first())

    override suspend fun update(transform: (AppPreferences) -> AppPreferences): AppResult<AppPreferences> =
        try {
            var updated = AppPreferences()
            dataStore.edit { prefs ->
                val current = mapPreferences(prefs)
                val next = transform(current)
                updated = next
                if (next != current) {
                    writePreferences(prefs, next)
                }
            }
            AppResult.Success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "PREFS_UPDATE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    private fun mapPreferences(prefs: Preferences): AppPreferences {
        val unit = enumOrDefault(prefs[KEY_UNIT], AmountUnit.K)
        val monthlyBudget =
            prefs[KEY_MONTHLY_BUDGET]
                ?.takeIf { it in 1L..Money.MAX_AMOUNT.amountVnd }
                ?.let(::Money)

        val reminderStatus = enumOrDefault(prefs[KEY_REMINDER_STATUS], ReminderStatus.ACTIVE)
        val reminderState =
            ReminderState(
                status = reminderStatus,
                consecutiveIgnored = (prefs[KEY_REMINDER_CONSECUTIVE_IGNORED] ?: 0).coerceAtLeast(0),
                pausedUntilEpochDay = prefs[KEY_REMINDER_PAUSED_UNTIL_EPOCH_DAY],
                lastNotifiedEpochDay = prefs[KEY_REMINDER_LAST_NOTIFIED_EPOCH_DAY],
            )

        return AppPreferences(
            unit = unit,
            monthlyBudget = monthlyBudget,
            reminderEnabled = prefs[KEY_REMINDER_ENABLED] ?: false,
            reminderMinuteOfDay =
                (prefs[KEY_REMINDER_MINUTE_OF_DAY] ?: DEFAULT_REMINDER_MINUTE)
                    .coerceIn(0, MAX_MINUTE_OF_DAY),
            reminderState = reminderState,
            reminderStoppedNoticePending = prefs[KEY_REMINDER_STOPPED_NOTICE_PENDING] ?: false,
            recapEnabled = prefs[KEY_RECAP_ENABLED] ?: false,
            recapMinuteOfDay =
                (prefs[KEY_RECAP_MINUTE_OF_DAY] ?: DEFAULT_RECAP_MINUTE)
                    .coerceIn(0, MAX_MINUTE_OF_DAY),
            recapIgnoredCount = (prefs[KEY_RECAP_IGNORED_COUNT] ?: 0).coerceAtLeast(0),
            recapAutoStopped = prefs[KEY_RECAP_AUTO_STOPPED] ?: false,
            recapStoppedNoticePending = prefs[KEY_RECAP_STOPPED_NOTICE_PENDING] ?: false,
            lastRecapNotifiedEpochDay = prefs[KEY_LAST_RECAP_NOTIFIED_EPOCH_DAY],
            soundOnSave = prefs[KEY_SOUND_ON_SAVE] ?: false,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            lockEnabled = prefs[KEY_LOCK_ENABLED] ?: false,
            lockTimeoutSec = (prefs[KEY_LOCK_TIMEOUT_SEC] ?: DEFAULT_LOCK_TIMEOUT_SEC).coerceAtLeast(0),
            pinHash = prefs[KEY_PIN_HASH],
            pinSalt = prefs[KEY_PIN_SALT],
            hideAmountsInNotificationsWhenLocked = prefs[KEY_HIDE_AMOUNTS_WHEN_LOCKED] ?: true,
            budgetAlertEnabled = prefs[KEY_BUDGET_ALERT_ENABLED] ?: true,
            categorySuggestionEnabled = prefs[KEY_CATEGORY_SUGGESTION_ENABLED] ?: true,
            lastBackupAtMillis = prefs[KEY_LAST_BACKUP_AT_MILLIS],
            chipOrderComputedAtMillis = prefs[KEY_CHIP_ORDER_COMPUTED_AT_MILLIS],
            chipOrderUserCustomized = prefs[KEY_CHIP_ORDER_USER_CUSTOMIZED] ?: false,
            installedAtMillis = (prefs[KEY_INSTALLED_AT_MILLIS] ?: 0L).coerceAtLeast(0L),
            savedEntryCount = (prefs[KEY_SAVED_ENTRY_COUNT] ?: 0).coerceAtLeast(0),
            widgetTipDismissed = prefs[KEY_WIDGET_TIP_DISMISSED] ?: false,
            widgetPlaced = prefs[KEY_WIDGET_PLACED] ?: false,
            budgetAlerted = decodeBudgetAlerted(prefs[KEY_BUDGET_ALERTED_JSON]),
            insightsShown = decodeInsightsShown(prefs[KEY_INSIGHTS_SHOWN_JSON]),
            draft = decodeDraft(prefs[KEY_ENTRY_DRAFT_JSON]),
            lastSelectedPocketId = prefs[KEY_LAST_SELECTED_POCKET_ID],
        )
    }

    private fun writePreferences(
        prefs: MutablePreferences,
        value: AppPreferences,
    ) {
        prefs[KEY_UNIT] = value.unit.name
        setOrRemove(prefs, KEY_MONTHLY_BUDGET, value.monthlyBudget?.amountVnd)
        prefs[KEY_REMINDER_ENABLED] = value.reminderEnabled
        prefs[KEY_REMINDER_MINUTE_OF_DAY] = value.reminderMinuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY)
        prefs[KEY_REMINDER_STATUS] = value.reminderState.status.name
        prefs[KEY_REMINDER_CONSECUTIVE_IGNORED] = value.reminderState.consecutiveIgnored.coerceAtLeast(0)
        setOrRemove(prefs, KEY_REMINDER_PAUSED_UNTIL_EPOCH_DAY, value.reminderState.pausedUntilEpochDay)
        setOrRemove(prefs, KEY_REMINDER_LAST_NOTIFIED_EPOCH_DAY, value.reminderState.lastNotifiedEpochDay)
        prefs[KEY_REMINDER_STOPPED_NOTICE_PENDING] = value.reminderStoppedNoticePending
        prefs[KEY_RECAP_ENABLED] = value.recapEnabled
        prefs[KEY_RECAP_MINUTE_OF_DAY] = value.recapMinuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY)
        prefs[KEY_RECAP_IGNORED_COUNT] = value.recapIgnoredCount.coerceAtLeast(0)
        prefs[KEY_RECAP_AUTO_STOPPED] = value.recapAutoStopped
        prefs[KEY_RECAP_STOPPED_NOTICE_PENDING] = value.recapStoppedNoticePending
        setOrRemove(prefs, KEY_LAST_RECAP_NOTIFIED_EPOCH_DAY, value.lastRecapNotifiedEpochDay)
        prefs[KEY_SOUND_ON_SAVE] = value.soundOnSave
        prefs[KEY_HAPTICS_ENABLED] = value.hapticsEnabled
        prefs[KEY_LOCK_ENABLED] = value.lockEnabled
        prefs[KEY_LOCK_TIMEOUT_SEC] = value.lockTimeoutSec.coerceAtLeast(0)
        setOrRemove(prefs, KEY_PIN_HASH, value.pinHash)
        setOrRemove(prefs, KEY_PIN_SALT, value.pinSalt)
        prefs[KEY_HIDE_AMOUNTS_WHEN_LOCKED] = value.hideAmountsInNotificationsWhenLocked
        prefs[KEY_BUDGET_ALERT_ENABLED] = value.budgetAlertEnabled
        prefs[KEY_CATEGORY_SUGGESTION_ENABLED] = value.categorySuggestionEnabled
        setOrRemove(prefs, KEY_LAST_BACKUP_AT_MILLIS, value.lastBackupAtMillis)
        setOrRemove(prefs, KEY_CHIP_ORDER_COMPUTED_AT_MILLIS, value.chipOrderComputedAtMillis)
        prefs[KEY_CHIP_ORDER_USER_CUSTOMIZED] = value.chipOrderUserCustomized
        prefs[KEY_INSTALLED_AT_MILLIS] = value.installedAtMillis.coerceAtLeast(0L)
        prefs[KEY_SAVED_ENTRY_COUNT] = value.savedEntryCount.coerceAtLeast(0)
        prefs[KEY_WIDGET_TIP_DISMISSED] = value.widgetTipDismissed
        prefs[KEY_WIDGET_PLACED] = value.widgetPlaced

        prefs[KEY_BUDGET_ALERTED_JSON] =
            json.encodeToString(
                value.budgetAlerted.mapValues { (_, thresholds) -> thresholds.sorted() },
            )
        prefs[KEY_INSIGHTS_SHOWN_JSON] =
            json.encodeToString(
                value.insightsShown.mapKeys { (type, _) -> type.name },
            )

        val draftJson =
            value.draft?.let { draft ->
                json.encodeToString(
                    EntryDraftDto(
                        expression = draft.expression,
                        tab = draft.tab.name,
                        categoryId = draft.categoryId,
                        pocketId = draft.pocketId,
                        toPocketId = draft.toPocketId,
                        note = draft.note,
                        savedAtMillis = draft.savedAtMillis,
                    ),
                )
            }
        setOrRemove(prefs, KEY_ENTRY_DRAFT_JSON, draftJson)
        setOrRemove(prefs, KEY_LAST_SELECTED_POCKET_ID, value.lastSelectedPocketId)
    }

    private fun decodeBudgetAlerted(raw: String?): Map<String, Set<Int>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json
                .decodeFromString<Map<String, List<Int>>>(raw)
                .mapValues { (_, list) -> list.toSet() }
        }.getOrDefault(emptyMap())
    }

    private fun decodeInsightsShown(raw: String?): Map<InsightType, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val rawMap = json.decodeFromString<Map<String, Long>>(raw)
            buildMap {
                rawMap.forEach { (key, timestamp) ->
                    InsightType.entries.firstOrNull { it.name == key }?.let { type ->
                        put(type, timestamp)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun decodeDraft(raw: String?): EntryDraft? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val dto = json.decodeFromString<EntryDraftDto>(raw)
            EntryDraft(
                expression = dto.expression,
                tab = enumOrDefault(dto.tab, TransactionType.EXPENSE),
                categoryId = dto.categoryId,
                pocketId = dto.pocketId,
                toPocketId = dto.toPocketId,
                note = dto.note,
                savedAtMillis = dto.savedAtMillis,
            )
        }.getOrNull()
    }

    private fun <T> setOrRemove(
        prefs: MutablePreferences,
        key: Preferences.Key<T>,
        value: T?,
    ) {
        if (value == null) {
            prefs.remove(key)
        } else {
            prefs[key] = value
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(
        raw: String?,
        default: T,
    ): T = if (raw == null) default else enumValues<T>().firstOrNull { it.name == raw } ?: default

    companion object {
        private const val TAG = "PreferencesDataStore"
        private const val DEFAULT_REMINDER_MINUTE = 21 * 60
        private const val DEFAULT_RECAP_MINUTE = 20 * 60
        private const val DEFAULT_LOCK_TIMEOUT_SEC = 30
        private const val MAX_MINUTE_OF_DAY = 23 * 60 + 59

        private val KEY_UNIT = stringPreferencesKey("unit")
        private val KEY_MONTHLY_BUDGET = longPreferencesKey("monthly_budget")
        private val KEY_REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        private val KEY_REMINDER_MINUTE_OF_DAY = intPreferencesKey("reminder_minute_of_day")
        private val KEY_REMINDER_STATUS = stringPreferencesKey("reminder_status")
        private val KEY_REMINDER_CONSECUTIVE_IGNORED = intPreferencesKey("reminder_consecutive_ignored")
        private val KEY_REMINDER_PAUSED_UNTIL_EPOCH_DAY = longPreferencesKey("reminder_paused_until_epoch_day")
        private val KEY_REMINDER_LAST_NOTIFIED_EPOCH_DAY = longPreferencesKey("reminder_last_notified_epoch_day")
        private val KEY_REMINDER_STOPPED_NOTICE_PENDING = booleanPreferencesKey("reminder_stopped_notice_pending")
        private val KEY_RECAP_ENABLED = booleanPreferencesKey("recap_enabled")
        private val KEY_RECAP_MINUTE_OF_DAY = intPreferencesKey("recap_minute_of_day")
        private val KEY_RECAP_IGNORED_COUNT = intPreferencesKey("recap_ignored_count")
        private val KEY_RECAP_AUTO_STOPPED = booleanPreferencesKey("recap_auto_stopped")
        private val KEY_RECAP_STOPPED_NOTICE_PENDING = booleanPreferencesKey("recap_stopped_notice_pending")
        private val KEY_LAST_RECAP_NOTIFIED_EPOCH_DAY = longPreferencesKey("last_recap_notified_epoch_day")
        private val KEY_SOUND_ON_SAVE = booleanPreferencesKey("sound_on_save")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        private val KEY_LOCK_TIMEOUT_SEC = intPreferencesKey("lock_timeout_sec")
        private val KEY_PIN_HASH = stringPreferencesKey("pin_hash")
        private val KEY_PIN_SALT = stringPreferencesKey("pin_salt")
        private val KEY_HIDE_AMOUNTS_WHEN_LOCKED = booleanPreferencesKey("hide_amounts_when_locked")
        private val KEY_BUDGET_ALERT_ENABLED = booleanPreferencesKey("budget_alert_enabled")
        private val KEY_CATEGORY_SUGGESTION_ENABLED = booleanPreferencesKey("category_suggestion_enabled")
        private val KEY_LAST_BACKUP_AT_MILLIS = longPreferencesKey("last_backup_at_millis")
        private val KEY_CHIP_ORDER_COMPUTED_AT_MILLIS = longPreferencesKey("chip_order_computed_at_millis")
        private val KEY_CHIP_ORDER_USER_CUSTOMIZED = booleanPreferencesKey("chip_order_user_customized")
        private val KEY_INSTALLED_AT_MILLIS = longPreferencesKey("installed_at_millis")
        private val KEY_SAVED_ENTRY_COUNT = intPreferencesKey("saved_entry_count")
        private val KEY_WIDGET_TIP_DISMISSED = booleanPreferencesKey("widget_tip_dismissed")
        private val KEY_WIDGET_PLACED = booleanPreferencesKey("widget_placed")
        private val KEY_BUDGET_ALERTED_JSON = stringPreferencesKey("budget_alerted_json")
        private val KEY_INSIGHTS_SHOWN_JSON = stringPreferencesKey("insights_shown_json")
        private val KEY_ENTRY_DRAFT_JSON = stringPreferencesKey("entry_draft_json")
        private val KEY_LAST_SELECTED_POCKET_ID = longPreferencesKey("last_selected_pocket_id")
    }
}

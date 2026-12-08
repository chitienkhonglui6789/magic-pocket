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
    val rawAmount: String = "",
    val type: String? = null,
    val pocketId: Long? = null,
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
            reminderEnabled = prefs[KEY_REMINDER_ENABLED] ?: false,
            reminderMinuteOfDay =
                (prefs[KEY_REMINDER_MINUTE_OF_DAY] ?: DEFAULT_REMINDER_MINUTE)
                    .coerceIn(0, MAX_MINUTE_OF_DAY),
            reminderState = reminderState,
            reminderStoppedNoticePending = prefs[KEY_REMINDER_STOPPED_NOTICE_PENDING] ?: false,
            soundOnSave = prefs[KEY_SOUND_ON_SAVE] ?: false,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            darkModeEnabled = prefs[KEY_DARK_MODE_ENABLED] ?: false,
            lockEnabled = prefs[KEY_LOCK_ENABLED] ?: false,
            lockTimeoutSec = (prefs[KEY_LOCK_TIMEOUT_SEC] ?: DEFAULT_LOCK_TIMEOUT_SEC).coerceAtLeast(0),
            pinHash = prefs[KEY_PIN_HASH],
            pinSalt = prefs[KEY_PIN_SALT],
            hideAmountsInNotificationsWhenLocked = prefs[KEY_HIDE_AMOUNTS_WHEN_LOCKED] ?: true,
            lastBackupAtMillis = prefs[KEY_LAST_BACKUP_AT_MILLIS],
            installedAtMillis = (prefs[KEY_INSTALLED_AT_MILLIS] ?: 0L).coerceAtLeast(0L),
            savedEntryCount = (prefs[KEY_SAVED_ENTRY_COUNT] ?: 0).coerceAtLeast(0),
            widgetPlaced = prefs[KEY_WIDGET_PLACED] ?: false,
            draft = decodeDraft(prefs[KEY_ENTRY_DRAFT_JSON]),
            lastSelectedPocketId = prefs[KEY_LAST_SELECTED_POCKET_ID],
        )
    }

    private fun writePreferences(
        prefs: MutablePreferences,
        value: AppPreferences,
    ) {
        prefs[KEY_UNIT] = value.unit.name
        prefs[KEY_REMINDER_ENABLED] = value.reminderEnabled
        prefs[KEY_REMINDER_MINUTE_OF_DAY] = value.reminderMinuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY)
        prefs[KEY_REMINDER_STATUS] = value.reminderState.status.name
        prefs[KEY_REMINDER_CONSECUTIVE_IGNORED] = value.reminderState.consecutiveIgnored.coerceAtLeast(0)
        setOrRemove(prefs, KEY_REMINDER_PAUSED_UNTIL_EPOCH_DAY, value.reminderState.pausedUntilEpochDay)
        setOrRemove(prefs, KEY_REMINDER_LAST_NOTIFIED_EPOCH_DAY, value.reminderState.lastNotifiedEpochDay)
        prefs[KEY_REMINDER_STOPPED_NOTICE_PENDING] = value.reminderStoppedNoticePending
        prefs[KEY_SOUND_ON_SAVE] = value.soundOnSave
        prefs[KEY_HAPTICS_ENABLED] = value.hapticsEnabled
        prefs[KEY_DARK_MODE_ENABLED] = value.darkModeEnabled
        prefs[KEY_LOCK_ENABLED] = value.lockEnabled
        prefs[KEY_LOCK_TIMEOUT_SEC] = value.lockTimeoutSec.coerceAtLeast(0)
        setOrRemove(prefs, KEY_PIN_HASH, value.pinHash)
        setOrRemove(prefs, KEY_PIN_SALT, value.pinSalt)
        prefs[KEY_HIDE_AMOUNTS_WHEN_LOCKED] = value.hideAmountsInNotificationsWhenLocked
        setOrRemove(prefs, KEY_LAST_BACKUP_AT_MILLIS, value.lastBackupAtMillis)
        prefs[KEY_INSTALLED_AT_MILLIS] = value.installedAtMillis.coerceAtLeast(0L)
        prefs[KEY_SAVED_ENTRY_COUNT] = value.savedEntryCount.coerceAtLeast(0)
        prefs[KEY_WIDGET_PLACED] = value.widgetPlaced

        val draftJson =
            value.draft?.let { draft ->
                json.encodeToString(
                    EntryDraftDto(
                        rawAmount = draft.rawAmount,
                        type = draft.type?.name,
                        pocketId = draft.pocketId,
                        note = draft.note,
                        savedAtMillis = draft.savedAtMillis,
                    ),
                )
            }
        setOrRemove(prefs, KEY_ENTRY_DRAFT_JSON, draftJson)
        setOrRemove(prefs, KEY_LAST_SELECTED_POCKET_ID, value.lastSelectedPocketId)
    }

    private fun decodeDraft(raw: String?): EntryDraft? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val dto = json.decodeFromString<EntryDraftDto>(raw)
            val parsedType =
                dto.type?.let { typeName ->
                    TransactionType.entries.firstOrNull {
                        it.name == typeName && (it == TransactionType.EXPENSE || it == TransactionType.INCOME)
                    }
                }
            EntryDraft(
                rawAmount = dto.rawAmount,
                type = parsedType,
                pocketId = dto.pocketId,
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
        private const val DEFAULT_LOCK_TIMEOUT_SEC = 30
        private const val MAX_MINUTE_OF_DAY = 23 * 60 + 59

        private val KEY_UNIT = stringPreferencesKey("unit")
        private val KEY_REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        private val KEY_REMINDER_MINUTE_OF_DAY = intPreferencesKey("reminder_minute_of_day")
        private val KEY_REMINDER_STATUS = stringPreferencesKey("reminder_status")
        private val KEY_REMINDER_CONSECUTIVE_IGNORED = intPreferencesKey("reminder_consecutive_ignored")
        private val KEY_REMINDER_PAUSED_UNTIL_EPOCH_DAY = longPreferencesKey("reminder_paused_until_epoch_day")
        private val KEY_REMINDER_LAST_NOTIFIED_EPOCH_DAY = longPreferencesKey("reminder_last_notified_epoch_day")
        private val KEY_REMINDER_STOPPED_NOTICE_PENDING = booleanPreferencesKey("reminder_stopped_notice_pending")
        private val KEY_SOUND_ON_SAVE = booleanPreferencesKey("sound_on_save")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_DARK_MODE_ENABLED = booleanPreferencesKey("dark_mode_enabled")
        private val KEY_LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        private val KEY_LOCK_TIMEOUT_SEC = intPreferencesKey("lock_timeout_sec")
        private val KEY_PIN_HASH = stringPreferencesKey("pin_hash")
        private val KEY_PIN_SALT = stringPreferencesKey("pin_salt")
        private val KEY_HIDE_AMOUNTS_WHEN_LOCKED = booleanPreferencesKey("hide_amounts_when_locked")
        private val KEY_LAST_BACKUP_AT_MILLIS = longPreferencesKey("last_backup_at_millis")
        private val KEY_INSTALLED_AT_MILLIS = longPreferencesKey("installed_at_millis")
        private val KEY_SAVED_ENTRY_COUNT = intPreferencesKey("saved_entry_count")
        private val KEY_WIDGET_PLACED = booleanPreferencesKey("widget_placed")
        private val KEY_ENTRY_DRAFT_JSON = stringPreferencesKey("entry_draft_json")
        private val KEY_LAST_SELECTED_POCKET_ID = longPreferencesKey("last_selected_pocket_id")
    }
}

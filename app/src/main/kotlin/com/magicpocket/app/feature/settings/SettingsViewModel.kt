package com.magicpocket.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magicpocket.app.R
import com.magicpocket.app.di.AppLockController
import com.magicpocket.app.di.ReminderSchedulerHook
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.toUiText
import com.magicpocket.data.backup.BackupManager
import com.magicpocket.data.backup.CsvExporter
import com.magicpocket.data.backup.RestoreInspection
import com.magicpocket.data.security.PinHasher
import com.magicpocket.domain.logic.ReminderPolicy
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.BackupError
import com.magicpocket.domain.repository.AppErrorLogRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.YearMonth
import kotlin.math.abs

class SettingsViewModel(
    private val appVersion: String,
    private val preferencesRepository: PreferencesRepository,
    private val transactionRepository: TransactionRepository,
    private val appErrorLogRepository: AppErrorLogRepository,
    private val backupManager: BackupManager,
    private val csvExporter: CsvExporter,
    private val widgetRefreshHook: WidgetRefreshHook,
    private val shortcutRefreshHook: ShortcutRefreshHook,
    private val reminderSchedulerHook: ReminderSchedulerHook,
    private val appLockController: AppLockController,
    val clock: AppClock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    isDogfoodAvailable: Boolean = false,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            SettingsUiState(
                appVersion = appVersion,
                isDogfoodAvailable = isDogfoodAvailable,
            ),
        )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<SettingsEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<SettingsEffect> = _effects.asSharedFlow()

    private var adaptiveSuggestionDismissed = false

    init {
        observeStreams()
        computeAdaptiveReminderSuggestion()
    }

    private fun observeStreams() {
        viewModelScope.launch {
            combine(
                preferencesRepository.observe(),
                appErrorLogRepository.observeLogs(),
            ) { prefs, logs ->
                prefs to logs
            }.collect { (prefs, logs) ->
                _uiState.update { current ->
                    current.copy(
                        preferences = prefs,
                        errorLogs = logs,
                    )
                }
            }
        }
    }

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetHapticsEnabled -> {
                viewModelScope.launch {
                    preferencesRepository.update { it.copy(hapticsEnabled = event.enabled) }
                }
            }

            is SettingsEvent.SetSoundOnSave -> {
                viewModelScope.launch {
                    preferencesRepository.update { it.copy(soundOnSave = event.enabled) }
                }
            }

            is SettingsEvent.SetDarkModeEnabled -> {
                viewModelScope.launch {
                    preferencesRepository.update { it.copy(darkModeEnabled = event.enabled) }
                }
            }

            is SettingsEvent.SetReminderEnabled -> {
                viewModelScope.launch {
                    preferencesRepository.update { current ->
                        val nextState =
                            if (event.enabled) {
                                ReminderPolicy.reEnableFromSettings(current.reminderState)
                            } else {
                                current.reminderState
                            }
                        current.copy(
                            reminderEnabled = event.enabled,
                            reminderState = nextState,
                            reminderStoppedNoticePending = false,
                        )
                    }
                    reminderSchedulerHook.rescheduleAll()
                    computeAdaptiveReminderSuggestion()
                }
            }

            is SettingsEvent.SetReminderTime -> {
                viewModelScope.launch {
                    preferencesRepository.update { current ->
                        current.copy(reminderMinuteOfDay = event.minuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY))
                    }
                    reminderSchedulerHook.rescheduleAll()
                    _uiState.update { it.copy(adaptiveReminderMinuteOfDay = null) }
                }
            }

            SettingsEvent.ApplyAdaptiveReminderTime -> {
                val suggested = _uiState.value.adaptiveReminderMinuteOfDay ?: return
                viewModelScope.launch {
                    preferencesRepository.update { current ->
                        current.copy(reminderMinuteOfDay = suggested)
                    }
                    reminderSchedulerHook.rescheduleAll()
                    adaptiveSuggestionDismissed = true
                    _uiState.update { it.copy(adaptiveReminderMinuteOfDay = null) }
                }
            }

            SettingsEvent.DismissAdaptiveReminderSuggestion -> {
                adaptiveSuggestionDismissed = true
                _uiState.update { it.copy(adaptiveReminderMinuteOfDay = null) }
            }

            SettingsEvent.DismissPendingRestore -> {
                _uiState.update { it.copy(pendingRestore = null) }
            }

            SettingsEvent.ConfirmPendingRestore -> {
                confirmRestore()
            }

            is SettingsEvent.SubmitEncryptedRestorePassword -> {
                submitEncryptedRestorePassword(event.password)
            }

            SettingsEvent.DismissPendingEncryptedRestore -> {
                _uiState.update {
                    it.copy(
                        pendingEncryptedRestore = null,
                        encryptedRestoreError = null,
                    )
                }
            }

            is SettingsEvent.SetLockEnabled -> {
                viewModelScope.launch {
                    val prefs = preferencesRepository.getSnapshot()
                    if (event.enabled && prefs.pinHash.isNullOrEmpty()) {
                        return@launch
                    }
                    preferencesRepository.update { it.copy(lockEnabled = event.enabled) }
                    if (!event.enabled) {
                        appLockController.onUserUnlocked()
                    }
                }
            }

            is SettingsEvent.DisableLockWithPin -> {
                disableLockWithPin(event.pin)
            }

            is SettingsEvent.SavePin -> {
                savePin(event.oldPin, event.newPin, event.enableLock)
            }

            is SettingsEvent.SetLockTimeout -> {
                viewModelScope.launch {
                    preferencesRepository.update { it.copy(lockTimeoutSec = event.timeoutSec.coerceAtLeast(0)) }
                }
            }

            is SettingsEvent.SetHideAmountsInNotifications -> {
                viewModelScope.launch {
                    preferencesRepository.update {
                        it.copy(hideAmountsInNotificationsWhenLocked = event.hide)
                    }
                }
            }

            SettingsEvent.ClearErrorLogs -> {
                viewModelScope.launch {
                    appErrorLogRepository.clear()
                    _effects.emit(
                        SettingsEffect.ShowMessage(UiText.StringResource(R.string.about_logs_cleared)),
                    )
                }
            }
        }
    }

    fun exportBackupToStream(
        outputStream: OutputStream,
        password: String? = null,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val result =
                try {
                    outputStream.use { stream ->
                        backupManager.exportToStream(stream, password = password)
                    }
                } finally {
                    _uiState.update { it.copy(isBackupBusy = false) }
                }

            when (result) {
                is AppResult.Success -> {
                    _effects.emit(
                        SettingsEffect.ShowMessage(
                            UiText.StringResource(R.string.backup_export_success),
                        ),
                    )
                }

                is AppResult.Failure -> {
                    _effects.emit(SettingsEffect.ShowMessage(mapBackupError(result.error)))
                }
            }
        }
    }

    fun prepareRestoreFromStream(inputStream: InputStream) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val result =
                try {
                    inputStream.use { stream ->
                        backupManager.inspectRestoreFromStream(stream)
                    }
                } finally {
                    _uiState.update { it.copy(isBackupBusy = false) }
                }

            when (result) {
                is AppResult.Success -> {
                    when (val inspection = result.value) {
                        is RestoreInspection.Ready -> {
                            _uiState.update {
                                it.copy(
                                    pendingRestore = inspection.prepared,
                                    pendingEncryptedRestore = null,
                                    encryptedRestoreError = null,
                                )
                            }
                        }

                        is RestoreInspection.NeedsPassword -> {
                            _uiState.update {
                                it.copy(
                                    pendingEncryptedRestore = inspection.envelope,
                                    encryptedRestoreError = null,
                                )
                            }
                        }
                    }
                }

                is AppResult.Failure -> {
                    _effects.emit(SettingsEffect.ShowMessage(mapBackupError(result.error)))
                }
            }
        }
    }

    private fun submitEncryptedRestorePassword(password: String) {
        val envelope = _uiState.value.pendingEncryptedRestore ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true, encryptedRestoreError = null) }
            val result =
                try {
                    backupManager.decryptAndPrepareRestore(envelope, password)
                } finally {
                    _uiState.update { it.copy(isBackupBusy = false) }
                }

            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            pendingEncryptedRestore = null,
                            encryptedRestoreError = null,
                            pendingRestore = result.value,
                        )
                    }
                }

                is AppResult.Failure -> {
                    val err = result.error
                    if (err is AppError.Backup && err.code == BackupError.WRONG_PASSWORD) {
                        _uiState.update {
                            it.copy(
                                encryptedRestoreError =
                                    UiText.StringResource(R.string.backup_err_wrong_password),
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                pendingEncryptedRestore = null,
                                encryptedRestoreError = null,
                            )
                        }
                        _effects.emit(SettingsEffect.ShowMessage(mapBackupError(err)))
                    }
                }
            }
        }
    }

    fun exportCsvToStream(
        period: CsvExportPeriod,
        outputStream: OutputStream,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val zoneId = clock.zoneId()
            val today = TimeBounds.todayDate(clock)
            val nowMillis = clock.nowMillis()
            val (startMillis, endMillis) =
                when (period) {
                    CsvExportPeriod.ALL -> {
                        0L to Long.MAX_VALUE
                    }

                    CsvExportPeriod.THIS_MONTH -> {
                        TimeBounds.monthRangeMillis(YearMonth.from(today), zoneId)
                    }

                    CsvExportPeriod.LAST_MONTH -> {
                        TimeBounds.monthRangeMillis(YearMonth.from(today).minusMonths(1), zoneId)
                    }

                    CsvExportPeriod.LAST_90_DAYS -> {
                        (nowMillis - 90L * MILLIS_PER_DAY) to (nowMillis + MILLIS_PER_DAY)
                    }
                }

            val result =
                try {
                    outputStream.use { stream ->
                        csvExporter.exportToStream(startMillis, endMillis, stream)
                    }
                } finally {
                    _uiState.update { it.copy(isBackupBusy = false) }
                }

            when (result) {
                is AppResult.Success -> {
                    _effects.emit(
                        SettingsEffect.ShowMessage(
                            UiText.StringResource(R.string.backup_csv_success),
                        ),
                    )
                }

                is AppResult.Failure -> {
                    _effects.emit(SettingsEffect.ShowMessage(mapBackupError(result.error)))
                }
            }
        }
    }

    private fun confirmRestore() {
        val prepared = _uiState.value.pendingRestore ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val result =
                try {
                    backupManager.executeRestore(prepared)
                } finally {
                    _uiState.update { it.copy(isBackupBusy = false, pendingRestore = null) }
                }

            when (result) {
                is AppResult.Success -> {
                    widgetRefreshHook.refresh()
                    shortcutRefreshHook.refreshDynamicShortcuts()
                    reminderSchedulerHook.rescheduleAll()
                    _effects.emit(
                        SettingsEffect.ShowMessage(
                            UiText.StringResource(R.string.backup_restore_success),
                        ),
                    )
                }

                is AppResult.Failure -> {
                    _effects.emit(SettingsEffect.ShowMessage(mapBackupError(result.error)))
                }
            }
        }
    }

    private fun savePin(
        oldPin: String?,
        newPin: String,
        enableLock: Boolean,
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.getSnapshot()
            val validOld =
                withContext(ioDispatcher) {
                    if (prefs.pinHash.isNullOrEmpty() || prefs.pinSalt.isNullOrEmpty()) {
                        true
                    } else {
                        PinHasher.verifyPin(
                            pin = oldPin.orEmpty(),
                            expectedHashBase64 = prefs.pinHash!!,
                            saltBase64 = prefs.pinSalt!!,
                        )
                    }
                }

            if (!validOld) {
                _effects.emit(SettingsEffect.PinSaveFailedWrongOld)
                return@launch
            }

            val hashed =
                withContext(ioDispatcher) {
                    PinHasher.hashPin(newPin)
                }

            preferencesRepository.update { current ->
                current.copy(
                    pinHash = hashed.hashBase64,
                    pinSalt = hashed.saltBase64,
                    lockEnabled = if (enableLock) true else current.lockEnabled,
                )
            }
            _effects.emit(SettingsEffect.PinSaved)
            _effects.emit(SettingsEffect.ShowMessage(UiText.StringResource(R.string.lock_pin_saved)))
        }
    }

    private fun disableLockWithPin(pin: String) {
        viewModelScope.launch {
            val prefs = preferencesRepository.getSnapshot()
            val validPin =
                withContext(ioDispatcher) {
                    if (prefs.pinHash.isNullOrEmpty() || prefs.pinSalt.isNullOrEmpty()) {
                        true
                    } else {
                        PinHasher.verifyPin(
                            pin = pin,
                            expectedHashBase64 = prefs.pinHash!!,
                            saltBase64 = prefs.pinSalt!!,
                        )
                    }
                }
            if (!validPin) {
                _effects.emit(SettingsEffect.PinSaveFailedWrongOld)
                return@launch
            }
            preferencesRepository.update { it.copy(lockEnabled = false) }
            appLockController.onUserUnlocked()
            _effects.emit(SettingsEffect.LockDisabled)
        }
    }

    private fun computeAdaptiveReminderSuggestion() {
        if (adaptiveSuggestionDismissed) return
        viewModelScope.launch {
            val prefs = preferencesRepository.getSnapshot()
            if (!prefs.reminderEnabled) {
                _uiState.update { it.copy(adaptiveReminderMinuteOfDay = null) }
                return@launch
            }

            val nowMillis = clock.nowMillis()
            val zoneId = clock.zoneId()
            val todayEpochDay = TimeBounds.todayEpochDay(clock)
            val earliestMillis = transactionRepository.getEarliestOccurredAtMillis() ?: return@launch
            val earliestEpochDay = TimeBounds.epochDayOf(earliestMillis, zoneId)
            if ((todayEpochDay - earliestEpochDay) < ADAPTIVE_MIN_DAYS) {
                _uiState.update { it.copy(adaptiveReminderMinuteOfDay = null) }
                return@launch
            }

            val lookbackStart = nowMillis - ADAPTIVE_LOOKBACK_DAYS * MILLIS_PER_DAY
            val txns = transactionRepository.getPeriodTransactions(lookbackStart, nowMillis + MILLIS_PER_DAY)
            val lastMinutesPerDay =
                txns
                    .groupBy { TimeBounds.epochDayOf(it.occurredAtMillis, zoneId) }
                    .values
                    .mapNotNull { dayTxns ->
                        val lastCreated = dayTxns.maxByOrNull { it.createdAtMillis } ?: return@mapNotNull null
                        val time = Instant.ofEpochMilli(lastCreated.createdAtMillis).atZone(zoneId).toLocalTime()
                        time.hour * 60 + time.minute
                    }.sorted()

            if (lastMinutesPerDay.size < ADAPTIVE_MIN_SAMPLES) {
                _uiState.update { it.copy(adaptiveReminderMinuteOfDay = null) }
                return@launch
            }

            val median = lastMinutesPerDay[lastMinutesPerDay.size / 2]
            val rounded = ((median + 7) / 15) * 15
            val coerced = rounded.coerceIn(0, MAX_MINUTE_OF_DAY)
            val diff = abs(coerced - prefs.reminderMinuteOfDay)
            _uiState.update {
                it.copy(
                    adaptiveReminderMinuteOfDay =
                        if (diff >= ADAPTIVE_MIN_DIFF_MINUTES) coerced else null,
                )
            }
        }
    }

    private fun mapBackupError(error: AppError): UiText =
        if (error is AppError.Backup) {
            when (error.code) {
                BackupError.INVALID_FORMAT -> UiText.StringResource(R.string.backup_err_invalid_format)
                BackupError.UNSUPPORTED_VERSION -> UiText.StringResource(R.string.backup_err_unsupported_version)
                BackupError.SCHEMA_TOO_NEW -> UiText.StringResource(R.string.backup_err_schema_too_new)
                BackupError.CHECKSUM_MISMATCH -> UiText.StringResource(R.string.backup_err_checksum_mismatch)
                BackupError.BROKEN_REFERENCE -> UiText.StringResource(R.string.backup_err_broken_reference)
                BackupError.PASSWORD_REQUIRED -> UiText.StringResource(R.string.backup_err_password_required)
                BackupError.WRONG_PASSWORD -> UiText.StringResource(R.string.backup_err_wrong_password)
                BackupError.IO_ERROR -> UiText.StringResource(R.string.backup_err_io)
            }
        } else {
            error.toUiText()
        }

    companion object {
        private const val MAX_MINUTE_OF_DAY = 23 * 60 + 59
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val ADAPTIVE_MIN_DAYS = 14L
        private const val ADAPTIVE_LOOKBACK_DAYS = 30L
        private const val ADAPTIVE_MIN_SAMPLES = 7
        private const val ADAPTIVE_MIN_DIFF_MINUTES = 30
    }
}

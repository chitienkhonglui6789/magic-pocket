package com.magicpocket.app.feature.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magicpocket.app.R
import com.magicpocket.app.di.DogfoodTelemetryHook
import com.magicpocket.app.di.NoOpDogfoodTelemetryHook
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.ui.components.FormatHelpers
import com.magicpocket.app.ui.components.LastSavedDisplay
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.toUiText
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.EntryDraft
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.AmountParser
import com.magicpocket.domain.parser.KeypadToken
import com.magicpocket.domain.parser.MoneyFormatter
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.AddTransactionRequest
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.UpdateTransaction
import com.magicpocket.domain.usecase.UpdateTransactionRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.math.abs

class EntryViewModel(
    private val args: EntryRouteArgs,
    @Volatile private var isQuickAddLockedMode: Boolean,
    private val addTransaction: AddTransaction,
    private val updateTransaction: UpdateTransaction,
    private val deleteTransaction: DeleteTransaction,
    private val pocketRepository: PocketRepository,
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val widgetRefreshHook: WidgetRefreshHook,
    private val shortcutRefreshHook: ShortcutRefreshHook,
    private val clock: AppClock,
    private val dogfoodTelemetryHook: DogfoodTelemetryHook = NoOpDogfoodTelemetryHook,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : ViewModel() {
    private val initialToday = TimeBounds.todayDate(clock)

    private val _uiState =
        MutableStateFlow(
            EntryUiState(
                selectedDate = initialToday,
                todayDate = initialToday,
                isQuickAddLockedMode = isQuickAddLockedMode,
            ),
        )
    val uiState: StateFlow<EntryUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<EntryEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<EntryEffect> = _effects.asSharedFlow()

    private var editingOriginalOccurredAtMillis: Long? = null
    private var editingOriginalCreatedAtMillis: Long? = null
    private var editingOriginalDate: LocalDate? = null
    private var editingOriginalPocketId: Long? = null

    @Volatile
    private var pendingResetAfterSubmittedSave: Boolean = false
    private var draftSaveJob: Job? = null
    private var clearDraftJob: Job? = null

    @Volatile
    private var draftGeneration: Long = 0L

    @Volatile
    private var draftDirtyInStore: Boolean = false
    private var postSaveClearJob: Job? = null
    private val currentDayFlow = MutableStateFlow(initialToday.toEpochDay())
    private val lockedSessionFlow = MutableStateFlow(LockedSessionState(lockedMode = isQuickAddLockedMode))

    @Volatile
    private var latestPrefs = AppPreferences()
    private var initializedInputs = false
    private var userTouchedInputs = false
    private var userToggledUnit = false
    private var lastObservedPrefsUnit: AmountUnit? = null

    init {
        dogfoodTelemetryHook.onEntryScreenOpened()
        observeCoreStreams()
        initializeInputsAndNotes()
    }

    private fun observeCoreStreams() {
        viewModelScope.launch {
            val prefsProjectionFlow =
                preferencesRepository
                    .observe()
                    .onEach { prefs ->
                        latestPrefs = prefs
                    }.map { prefs ->
                        EntryPrefsProjection(
                            unit = prefs.unit,
                            soundOnSave = prefs.soundOnSave,
                            lastSelectedPocketId = prefs.lastSelectedPocketId,
                            savedEntryCount = prefs.savedEntryCount,
                        )
                    }.distinctUntilChanged()

            combine(
                prefsProjectionFlow,
                pocketRepository.observeActiveWithBalances(),
                transactionRepository.observeLatest(),
                currentDayFlow,
                lockedSessionFlow,
            ) { prefs, pockets, latestTxn, epochDay, session ->
                CoreStreamTuple(
                    prefs = prefs,
                    pockets = pockets,
                    latestTxn = latestTxn,
                    epochDay = epochDay,
                    session = session,
                )
            }.collect { (prefs, pockets, latestTxn, epochDay, session) ->
                val (todayStart, todayEnd) = TimeBounds.dayRangeMillis(epochDay, clock.zoneId())
                val current = _uiState.value

                val resolvedPocketId =
                    if (current.isEditMode && editingOriginalPocketId != null &&
                        current.selectedPocketId == editingOriginalPocketId
                    ) {
                        editingOriginalPocketId
                    } else {
                        resolveSelectedPocketId(
                            current.selectedPocketId,
                            pockets,
                            prefs.lastSelectedPocketId,
                        )
                    }

                val sessionTxn =
                    session.lastSessionSavedTxn?.let { saved ->
                        if (latestTxn?.id == saved.id) {
                            latestTxn
                        } else {
                            withContext(ioDispatcher) { transactionRepository.getById(saved.id) }
                        }
                    }

                val lastSaved =
                    buildLastSavedDisplay(
                        latestTxn = latestTxn,
                        sessionLatestTxn = sessionTxn,
                        todayEpochDay = epochDay,
                        todayStart = todayStart,
                        todayEnd = todayEnd,
                        pockets = pockets,
                        archivedEditingPocket = current.archivedEditingPocket,
                        saveNonce = current.saveSuccessNonce,
                        sessionState = session,
                    )

                val prevObservedUnit = lastObservedPrefsUnit
                lastObservedPrefsUnit = prefs.unit

                _uiState.update { state ->
                    val prefsUnitChanged =
                        initializedInputs &&
                            prevObservedUnit != null &&
                            prefs.unit != prevObservedUnit &&
                            state.unit != prefs.unit
                    val nextRawAmount =
                        if (prefsUnitChanged) {
                            AmountParser.sanitizeOnUnitSwitch(state.rawAmount, prefs.unit)
                        } else {
                            state.rawAmount
                        }
                    val nextUnit = if (prefsUnitChanged) prefs.unit else state.unit
                    val nextParsed =
                        if (prefsUnitChanged) {
                            AmountParser.parse(nextRawAmount, nextUnit)
                        } else {
                            state.parseResult
                        }
                    state.copy(
                        unit = nextUnit,
                        rawAmount = nextRawAmount,
                        parseResult = nextParsed,
                        activePockets = pockets,
                        selectedPocketId = resolvedPocketId,
                        lastSavedDisplay = lastSaved,
                        showFirstRunPlaceholder = prefs.savedEntryCount == 0 && !state.isEditMode,
                        isQuickAddLockedMode = session.lockedMode,
                        soundOnSave = prefs.soundOnSave,
                    )
                }
            }
        }
    }

    private fun initializeInputsAndNotes() {
        viewModelScope.launch {
            val initSnapshot =
                withContext(ioDispatcher) {
                    val prefs = preferencesRepository.getSnapshot()
                    val pockets = pocketRepository.observeActiveWithBalances().first()
                    val notes =
                        if (isQuickAddLockedMode) {
                            emptyList()
                        } else {
                            transactionRepository.getAllNotes(RECENT_NOTES_LIMIT)
                        }
                    val editTxn = args.editTransactionId?.let { transactionRepository.getById(it) }
                    val archivedPocket =
                        if (editTxn != null && pockets.none { it.pocket.id == editTxn.pocketId }) {
                            pocketRepository.observeAllWithBalances().first().firstOrNull {
                                it.pocket.id == editTxn.pocketId
                            }
                        } else {
                            null
                        }
                    val repeatTxn =
                        if (args.editTransactionId == null) {
                            args.repeatTransactionId?.let { transactionRepository.getById(it) }
                        } else {
                            null
                        }
                    InitSnapshot(
                        prefs = prefs,
                        pockets = pockets,
                        notes = notes,
                        editTxn = editTxn,
                        repeatTxn = repeatTxn,
                        archivedEditingPocket = archivedPocket,
                    )
                }

            val prefs = initSnapshot.prefs
            val pockets = initSnapshot.pockets
            val notes = initSnapshot.notes
            val today = TimeBounds.todayDate(clock)

            latestPrefs = prefs
            draftDirtyInStore = prefs.draft != null

            val initialUnit = prefs.unit
            var initialType: TransactionType? = null
            var initialRawAmount = ""
            var initialPocketId = resolveSelectedPocketId(null, pockets, prefs.lastSelectedPocketId)
            var initialDate = today
            var initialNote = ""
            var isEditMode = false
            var editingId: Long? = null

            when {
                args.editTransactionId != null -> {
                    val txn = initSnapshot.editTxn
                    if (txn != null && txn.type == TransactionType.ADJUSTMENT) {
                        _effects.emit(
                            EntryEffect.ShowMessage(
                                UiText.StringResource(R.string.error_cannot_edit_adjustment),
                            ),
                        )
                        _effects.emit(EntryEffect.NavigateBackAfterEdit)
                    } else if (txn != null) {
                        isEditMode = true
                        editingId = txn.id
                        initialType = txn.type
                        initialRawAmount = expressionFromVnd(txn.amount, initialUnit)
                        initialPocketId = txn.pocketId
                        val txnDate = TimeBounds.localDateOf(txn.occurredAtMillis, clock.zoneId())
                        initialDate = txnDate
                        editingOriginalOccurredAtMillis = txn.occurredAtMillis
                        editingOriginalCreatedAtMillis = txn.createdAtMillis
                        editingOriginalDate = txnDate
                        editingOriginalPocketId = txn.pocketId
                        initialNote = txn.note.orEmpty()
                    }
                }

                args.repeatTransactionId != null -> {
                    val txn = initSnapshot.repeatTxn
                    if (txn != null && txn.type != TransactionType.ADJUSTMENT) {
                        initialType = txn.type
                        initialRawAmount = expressionFromVnd(txn.amount, initialUnit)
                        initialPocketId = resolveSelectedPocketId(txn.pocketId, pockets, prefs.lastSelectedPocketId)
                        initialDate = today
                        initialNote = txn.note.orEmpty()
                    }
                }

                hasExplicitPrefill(args) -> {
                    initialType =
                        when (args.type?.trim()?.lowercase()) {
                            null, "" -> null
                            "income" -> TransactionType.INCOME
                            else -> TransactionType.EXPENSE
                        }
                    args.amountVnd?.takeIf { it in 1L..Money.MAX_AMOUNT.amountVnd }?.let { amount ->
                        initialRawAmount = expressionFromVnd(Money(amount), initialUnit)
                    }
                    args.pocketId?.let { pId ->
                        if (pockets.any { it.pocket.id == pId }) {
                            initialPocketId = pId
                        }
                    }
                    args.dateEpochDay?.let { epochDay ->
                        val candidate = LocalDate.ofEpochDay(epochDay)
                        if (!candidate.isAfter(today.plusDays(1))) {
                            initialDate = candidate
                        }
                    }
                    args.note?.let { raw ->
                        initialNote = raw.trim().take(NoteNormalizer.MAX_NOTE_LENGTH)
                    }
                }

                !isQuickAddLockedMode -> {
                    val draft = prefs.draft
                    val now = clock.nowMillis()
                    if (draft != null &&
                        (now - draft.savedAtMillis) in 0L..DRAFT_TTL_MILLIS &&
                        (draft.rawAmount.isNotEmpty() || draft.note.isNotEmpty() || draft.type != null)
                    ) {
                        initialType =
                            draft.type?.takeIf {
                                it == TransactionType.EXPENSE || it == TransactionType.INCOME
                            }
                        initialRawAmount = draft.rawAmount
                        draft.pocketId?.takeIf { id -> pockets.any { it.pocket.id == id } }?.let {
                            initialPocketId = it
                        }
                        initialNote = draft.note
                        if (!userTouchedInputs) {
                            _effects.emit(
                                EntryEffect.ShowMessage(UiText.StringResource(R.string.draft_restored_notice)),
                            )
                        }
                    }
                }
            }

            val parsed = AmountParser.parse(initialRawAmount, initialUnit)

            initializedInputs = true
            _uiState.update { state ->
                val safeNotes =
                    if (isQuickAddLockedMode || state.isQuickAddLockedMode) {
                        emptyList()
                    } else {
                        notes
                    }
                if (userTouchedInputs) {
                    val keptPocketId = state.selectedPocketId ?: initialPocketId
                    val shouldApplyInitialUnit = !userToggledUnit && state.unit != initialUnit
                    val nextUnit = if (shouldApplyInitialUnit) initialUnit else state.unit
                    val nextRawAmount =
                        if (shouldApplyInitialUnit) {
                            AmountParser.sanitizeOnUnitSwitch(state.rawAmount, nextUnit)
                        } else {
                            state.rawAmount
                        }
                    val nextParsed =
                        if (shouldApplyInitialUnit) {
                            AmountParser.parse(nextRawAmount, nextUnit)
                        } else {
                            state.parseResult
                        }
                    state.copy(
                        unit = nextUnit,
                        rawAmount = nextRawAmount,
                        parseResult = nextParsed,
                        activePockets = pockets,
                        archivedEditingPocket = initSnapshot.archivedEditingPocket,
                        selectedPocketId = keptPocketId,
                        recentNotes = safeNotes,
                        showFirstRunPlaceholder = prefs.savedEntryCount == 0 && !state.isEditMode,
                        soundOnSave = prefs.soundOnSave,
                    )
                } else {
                    state.copy(
                        isEditMode = isEditMode,
                        editingTransactionId = editingId,
                        selectedType = initialType,
                        rawAmount = initialRawAmount,
                        unit = initialUnit,
                        parseResult = parsed,
                        selectedPocketId = initialPocketId,
                        selectedDate = initialDate,
                        todayDate = today,
                        note = initialNote,
                        activePockets = pockets,
                        archivedEditingPocket = initSnapshot.archivedEditingPocket,
                        recentNotes = safeNotes,
                        showFirstRunPlaceholder = prefs.savedEntryCount == 0 && !isEditMode,
                        soundOnSave = prefs.soundOnSave,
                    )
                }
            }
        }
    }

    fun onEvent(event: EntryEvent) {
        when (event) {
            is EntryEvent.SelectType -> {
                handleSelectType(event.type)
            }

            is EntryEvent.OnKeypadToken -> {
                handleKeypadToken(event.token)
            }

            EntryEvent.ToggleUnit -> {
                handleToggleUnit()
            }

            is EntryEvent.SelectDate -> {
                handleSelectDate(event.date)
            }

            EntryEvent.ToggleDateChips -> {
                _uiState.update { it.copy(showDateChips = !it.showDateChips) }
            }

            EntryEvent.OpenPocketSheet -> {
                _uiState.update { it.copy(showPocketSheet = true) }
            }

            EntryEvent.ClosePocketSheet -> {
                _uiState.update { it.copy(showPocketSheet = false) }
            }

            is EntryEvent.SelectPocket -> {
                handleSelectPocket(event.pocketId)
            }

            EntryEvent.OpenNoteSheet -> {
                _uiState.update { it.copy(showNoteSheet = true) }
            }

            EntryEvent.CloseNoteSheet -> {
                _uiState.update { it.copy(showNoteSheet = false) }
            }

            is EntryEvent.UpdateNote -> {
                handleUpdateNote(event.note)
            }

            EntryEvent.Save -> {
                handleSave()
            }

            EntryEvent.RetrySave -> {
                handleSave()
            }

            is EntryEvent.UndoLastTransaction -> {
                handleUndoLastTransaction(event.transaction)
            }

            is EntryEvent.EditLastTransaction -> {
                viewModelScope.launch {
                    _effects.emit(EntryEffect.NavigateToEditTransaction(event.transactionId))
                }
            }

            EntryEvent.CancelEdit -> {
                viewModelScope.launch {
                    _effects.emit(EntryEffect.NavigateBackAfterEdit)
                }
            }
        }
    }

    private fun handleSelectType(type: TransactionType) {
        if (type != TransactionType.EXPENSE && type != TransactionType.INCOME) return
        userTouchedInputs = true
        consumePendingResetIfSaving()
        syncCurrentDay()
        postSaveClearJob?.cancel()
        _uiState.update { state ->
            state.copy(
                selectedType = type,
                saveError = null,
                postSaveSubline = null,
            )
        }
        scheduleDraftSave()
    }

    private fun handleKeypadToken(token: KeypadToken) {
        when (token) {
            KeypadToken.SELECT_INCOME -> {
                handleSelectType(TransactionType.INCOME)
                return
            }

            KeypadToken.SELECT_EXPENSE -> {
                handleSelectType(TransactionType.EXPENSE)
                return
            }

            else -> {
                Unit
            }
        }

        userTouchedInputs = true
        consumePendingResetIfSaving()
        syncCurrentDay()
        postSaveClearJob?.cancel()

        _uiState.update { state ->
            when (token) {
                KeypadToken.CLEAR -> {
                    state.copy(
                        rawAmount = "",
                        selectedType = null,
                        parseResult = AmountParseResult.Empty,
                        saveError = null,
                        postSaveSubline = null,
                    )
                }

                KeypadToken.BACKSPACE -> {
                    if (state.rawAmount.isEmpty()) {
                        state.copy(
                            selectedType = null,
                            saveError = null,
                            postSaveSubline = null,
                        )
                    } else {
                        val nextRaw = AmountParser.appendToken(state.rawAmount, token, state.unit)
                        val parsed = AmountParser.parse(nextRaw, state.unit)
                        state.copy(
                            rawAmount = nextRaw,
                            parseResult = parsed,
                            saveError = null,
                            postSaveSubline = null,
                        )
                    }
                }

                else -> {
                    val nextRaw = AmountParser.appendToken(state.rawAmount, token, state.unit)
                    val parsed = AmountParser.parse(nextRaw, state.unit)
                    state.copy(
                        rawAmount = nextRaw,
                        parseResult = parsed,
                        saveError = null,
                        postSaveSubline = null,
                    )
                }
            }
        }
        scheduleDraftSave()
    }

    private fun handleToggleUnit() {
        userTouchedInputs = true
        userToggledUnit = true
        consumePendingResetIfSaving()
        syncCurrentDay()
        postSaveClearJob?.cancel()
        var targetUnit = AmountUnit.K
        _uiState.update { state ->
            targetUnit = if (state.unit == AmountUnit.K) AmountUnit.D else AmountUnit.K
            val sanitized = AmountParser.sanitizeOnUnitSwitch(state.rawAmount, targetUnit)
            val parsed = AmountParser.parse(sanitized, targetUnit)
            state.copy(
                unit = targetUnit,
                rawAmount = sanitized,
                parseResult = parsed,
                saveError = null,
                postSaveSubline = null,
            )
        }
        scheduleDraftSave()
        viewModelScope.launch(ioDispatcher + NonCancellable) {
            preferencesRepository.update { current ->
                if (current.unit == targetUnit) current else current.copy(unit = targetUnit)
            }
        }
    }

    private fun handleSelectDate(date: LocalDate) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        _uiState.update { it.copy(selectedDate = date, showDateChips = false, saveError = null) }
    }

    private fun handleSelectPocket(pocketId: Long) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        _uiState.update { state ->
            state.copy(
                selectedPocketId = pocketId,
                showPocketSheet = false,
                saveError = null,
            )
        }
        scheduleDraftSave()
    }

    private fun handleUpdateNote(rawNote: String) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        val trimmed = rawNote.take(NoteNormalizer.MAX_NOTE_LENGTH)
        _uiState.update { it.copy(note = trimmed, saveError = null) }
        scheduleDraftSave()
    }

    private fun handleSave() {
        if (_uiState.value.isSaving) return
        syncCurrentDay()
        val state = _uiState.value
        val type =
            state.selectedType?.takeIf {
                it == TransactionType.EXPENSE || it == TransactionType.INCOME
            } ?: return
        val valid = state.parseResult as? AmountParseResult.Valid ?: return
        val pocketId = state.selectedPocketId ?: return

        _uiState.update { it.copy(isSaving = true, saveError = null) }

        viewModelScope.launch {
            val note = NoteNormalizer.trimToNull(state.note)

            if (state.isEditMode && state.editingTransactionId != null) {
                val editingId = state.editingTransactionId
                val occurredAtMillis =
                    if (editingOriginalOccurredAtMillis != null && state.selectedDate == editingOriginalDate) {
                        editingOriginalOccurredAtMillis!!
                    } else {
                        TimeBounds.occurredAtForDate(state.selectedDate, clock)
                    }

                val result =
                    withContext(ioDispatcher) {
                        updateTransaction(
                            UpdateTransactionRequest(
                                id = editingId,
                                type = type,
                                amount = valid.amount,
                                pocketId = pocketId,
                                note = note,
                                occurredAtMillis = occurredAtMillis,
                            ),
                        )
                    }
                when (result) {
                    is AppResult.Success -> {
                        dogfoodTelemetryHook.onTransactionSaved(
                            isEdit = true,
                            originalCreatedAtMillis = editingOriginalCreatedAtMillis,
                        )
                        _uiState.update { it.copy(isSaving = false) }
                        launchPostSaveSideEffects()
                        _effects.emit(EntryEffect.PlaySaveFeedback(state.soundOnSave))
                        _effects.emit(EntryEffect.NavigateBackAfterEdit)
                    }

                    is AppResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                saveError = result.error.toUiText(),
                            )
                        }
                    }
                }
            } else {
                val submittedRawAmount = state.rawAmount
                val submittedType = state.selectedType
                val submittedNote = state.note
                pendingResetAfterSubmittedSave = true
                val occurredAtMillis = TimeBounds.occurredAtForDate(state.selectedDate, clock)

                val result =
                    withContext(ioDispatcher) {
                        addTransaction(
                            AddTransactionRequest(
                                type = type,
                                amount = valid.amount,
                                pocketId = pocketId,
                                note = note,
                                occurredAtMillis = occurredAtMillis,
                            ),
                        )
                    }
                when (result) {
                    is AppResult.Success -> {
                        val addedTxn = result.value
                        val startedNextEntry = !pendingResetAfterSubmittedSave
                        pendingResetAfterSubmittedSave = false
                        draftSaveJob?.cancel()
                        dogfoodTelemetryHook.onTransactionSaved(
                            isEdit = false,
                            originalCreatedAtMillis = null,
                        )
                        lockedSessionFlow.update {
                            it.copy(
                                savedIds = it.savedIds + addedTxn.id,
                                lastSessionSavedTxn = addedTxn,
                            )
                        }
                        val signPrefix = if (addedTxn.type == TransactionType.INCOME) "+" else "−"
                        val animCompact = signPrefix + MoneyFormatter.formatCompact(addedTxn.amount)
                        val immediatePostSaveSubline =
                            if (!isQuickAddLockedMode) {
                                UiText.StringResource(
                                    R.string.entry_subline_saved_format,
                                    signPrefix + MoneyFormatter.formatFull(addedTxn.amount),
                                )
                            } else {
                                null
                            }

                        _uiState.update { current ->
                            val keepRawAmount = startedNextEntry || current.rawAmount != submittedRawAmount
                            val keepType = startedNextEntry || current.selectedType != submittedType
                            val keepNote = startedNextEntry || current.note != submittedNote
                            val shouldResetAmount = !keepRawAmount
                            current.copy(
                                isSaving = false,
                                rawAmount = if (shouldResetAmount) "" else current.rawAmount,
                                parseResult =
                                    if (shouldResetAmount) AmountParseResult.Empty else current.parseResult,
                                selectedType = if (!keepType) null else current.selectedType,
                                note = if (!keepNote) "" else current.note,
                                postSaveSubline =
                                    if (shouldResetAmount && !keepType) {
                                        immediatePostSaveSubline
                                    } else {
                                        current.postSaveSubline
                                    },
                                saveSuccessNonce = current.saveSuccessNonce + 1,
                                lastSavedAnimationText = animCompact,
                                saveError = null,
                            )
                        }

                        if (immediatePostSaveSubline != null &&
                            _uiState.value.rawAmount.isEmpty() &&
                            _uiState.value.selectedType == null
                        ) {
                            schedulePostSaveSublineClear()
                        }

                        launchClearDraftIfNeeded()
                        launchPostSaveSideEffects()
                        if (!isQuickAddLockedMode) {
                            launchRefreshRecentNotes()
                        }

                        _effects.emit(EntryEffect.PlaySaveFeedback(state.soundOnSave))
                    }

                    is AppResult.Failure -> {
                        pendingResetAfterSubmittedSave = false
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                saveError = result.error.toUiText(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun consumePendingResetIfSaving() {
        if (!pendingResetAfterSubmittedSave) return
        pendingResetAfterSubmittedSave = false
        _uiState.update { current ->
            current.copy(
                rawAmount = "",
                selectedType = null,
                parseResult = AmountParseResult.Empty,
                note = "",
                saveError = null,
                postSaveSubline = null,
            )
        }
    }

    private fun handleUndoLastTransaction(transaction: Transaction) {
        viewModelScope.launch {
            when (val res = withContext(ioDispatcher) { deleteTransaction(transaction.id) }) {
                is AppResult.Success -> {
                    dogfoodTelemetryHook.onUndoPerformed()
                    lockedSessionFlow.update {
                        it.copy(
                            savedIds = it.savedIds - transaction.id,
                            lastSessionSavedTxn =
                                if (it.lastSessionSavedTxn?.id == transaction.id) {
                                    null
                                } else {
                                    it.lastSessionSavedTxn
                                },
                        )
                    }
                    postSaveClearJob?.cancel()
                    _uiState.update { it.copy(postSaveSubline = null) }
                    viewModelScope.launch(ioDispatcher + NonCancellable) {
                        widgetRefreshHook.refresh()
                        shortcutRefreshHook.refreshDynamicShortcuts()
                    }
                }

                is AppResult.Failure -> {
                    _effects.emit(EntryEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun scheduleDraftSave() {
        if (_uiState.value.isEditMode || isQuickAddLockedMode) return
        draftGeneration++
        val targetGen = draftGeneration
        clearDraftJob?.cancel()
        draftSaveJob?.cancel()
        draftSaveJob =
            viewModelScope.launch {
                delay(DRAFT_SAVE_DEBOUNCE_MS)
                if (targetGen != draftGeneration) return@launch
                val state = _uiState.value
                if (state.isEditMode) return@launch
                val draft =
                    if (state.rawAmount.isEmpty() &&
                        state.note.isEmpty() &&
                        state.selectedType == null
                    ) {
                        null
                    } else {
                        EntryDraft(
                            rawAmount = state.rawAmount,
                            type = state.selectedType,
                            pocketId = state.selectedPocketId,
                            note = state.note,
                            savedAtMillis = clock.nowMillis(),
                        )
                    }
                withContext(ioDispatcher) {
                    if (targetGen != draftGeneration) return@withContext
                    if (draft != null || latestPrefs.draft != null || draftDirtyInStore) {
                        draftDirtyInStore = draft != null
                        preferencesRepository.update { current ->
                            if (targetGen != draftGeneration || current.draft == draft) {
                                current
                            } else {
                                current.copy(draft = draft)
                            }
                        }
                    }
                }
            }
    }

    private fun launchClearDraftIfNeeded() {
        if (isQuickAddLockedMode) return
        draftGeneration++
        val clearGen = draftGeneration
        draftSaveJob?.cancel()
        clearDraftJob?.cancel()
        if (latestPrefs.draft == null && !draftDirtyInStore) {
            return
        }
        clearDraftJob =
            viewModelScope.launch(ioDispatcher + NonCancellable) {
                if (clearGen != draftGeneration) return@launch
                draftDirtyInStore = false
                preferencesRepository.update { current ->
                    if (clearGen != draftGeneration || current.draft == null) {
                        current
                    } else {
                        current.copy(draft = null)
                    }
                }
            }
    }

    private fun launchPostSaveSideEffects() {
        viewModelScope.launch(ioDispatcher + NonCancellable) {
            widgetRefreshHook.refresh()
            shortcutRefreshHook.refreshDynamicShortcuts()
        }
    }

    private fun launchRefreshRecentNotes() {
        viewModelScope.launch {
            val updatedNotes =
                withContext(ioDispatcher) {
                    if (isQuickAddLockedMode) {
                        emptyList()
                    } else {
                        transactionRepository.getAllNotes(RECENT_NOTES_LIMIT)
                    }
                }
            _uiState.update { current ->
                val safeNotes =
                    if (isQuickAddLockedMode || current.isQuickAddLockedMode) {
                        emptyList()
                    } else {
                        updatedNotes
                    }
                current.copy(recentNotes = safeNotes)
            }
        }
    }

    fun setQuickAddLockedMode(locked: Boolean) {
        if (isQuickAddLockedMode == locked) return
        isQuickAddLockedMode = locked
        lockedSessionFlow.update { it.copy(lockedMode = locked) }
        _uiState.update { current ->
            current.copy(
                isQuickAddLockedMode = locked,
                recentNotes = if (locked) emptyList() else current.recentNotes,
                postSaveSubline = if (locked) null else current.postSaveSubline,
            )
        }
        if (!locked) {
            viewModelScope.launch {
                val notes = withContext(ioDispatcher) { transactionRepository.getAllNotes(RECENT_NOTES_LIMIT) }
                _uiState.update { current ->
                    val safeNotes =
                        if (isQuickAddLockedMode || current.isQuickAddLockedMode) {
                            emptyList()
                        } else {
                            notes
                        }
                    current.copy(recentNotes = safeNotes)
                }
            }
        }
    }

    private fun schedulePostSaveSublineClear() {
        postSaveClearJob?.cancel()
        postSaveClearJob =
            viewModelScope.launch {
                delay(POST_SAVE_SUBLINE_DURATION_MS)
                _uiState.update { it.copy(postSaveSubline = null) }
            }
    }

    private fun syncCurrentDay() {
        val actualToday = TimeBounds.todayDate(clock)
        val actualEpochDay = actualToday.toEpochDay()
        if (currentDayFlow.value != actualEpochDay) {
            currentDayFlow.value = actualEpochDay
            lockedSessionFlow.value = LockedSessionState(lockedMode = isQuickAddLockedMode)
            _uiState.update { state ->
                val updatedSelected =
                    if (state.selectedDate == state.todayDate) actualToday else state.selectedDate
                state.copy(
                    todayDate = actualToday,
                    selectedDate = updatedSelected,
                )
            }
        }
    }

    private fun buildLastSavedDisplay(
        latestTxn: Transaction?,
        sessionLatestTxn: Transaction?,
        todayEpochDay: Long,
        todayStart: Long,
        todayEnd: Long,
        pockets: List<PocketWithBalance>,
        archivedEditingPocket: PocketWithBalance?,
        saveNonce: Int,
        sessionState: LockedSessionState,
    ): LastSavedDisplay {
        val visibleLatest =
            sessionLatestTxn
                ?: latestTxn?.takeIf { txn ->
                    txn.occurredAtMillis in todayStart until todayEnd &&
                        (!isQuickAddLockedMode || txn.id in sessionState.savedIds)
                }
        if (visibleLatest != null) {
            val allLookupPockets =
                if (archivedEditingPocket != null) pockets + archivedEditingPocket else pockets
            val pocketName =
                allLookupPockets
                    .firstOrNull { it.pocket.id == visibleLatest.pocketId }
                    ?.pocket
                    ?.name
                    .orEmpty()
            val txnEpochDay = TimeBounds.epochDayOf(visibleLatest.occurredAtMillis, clock.zoneId())
            val dateLabel =
                if (txnEpochDay != todayEpochDay) {
                    FormatHelpers.formatRelativeDateUiText(
                        epochDay = txnEpochDay,
                        todayEpochDay = todayEpochDay,
                    )
                } else {
                    null
                }
            return LastSavedDisplay.TransactionSaved(
                transaction = visibleLatest,
                pocketName = pocketName,
                saveNonce = saveNonce,
                dateLabel = dateLabel,
            )
        }
        return LastSavedDisplay.EmptyToday
    }

    private fun resolveSelectedPocketId(
        currentId: Long?,
        pockets: List<PocketWithBalance>,
        lastSelectedPocketId: Long?,
    ): Long? {
        if (pockets.isEmpty()) return null
        currentId?.takeIf { id -> pockets.any { it.pocket.id == id } }?.let { return it }
        lastSelectedPocketId?.takeIf { id -> pockets.any { it.pocket.id == id } }?.let { return it }
        return pockets.first().pocket.id
    }

    private fun hasExplicitPrefill(args: EntryRouteArgs): Boolean =
        args.type != null ||
            args.amountVnd != null ||
            args.pocketId != null ||
            args.dateEpochDay != null ||
            args.note != null

    private fun expressionFromVnd(
        money: Money,
        unit: AmountUnit,
    ): String {
        val absVnd = abs(money.amountVnd)
        if (absVnd == 0L) return ""
        return when (unit) {
            AmountUnit.K -> {
                BigDecimal(absVnd)
                    .divide(BigDecimal(1_000L))
                    .stripTrailingZeros()
                    .toPlainString()
            }

            AmountUnit.D -> {
                absVnd.toString()
            }
        }
    }

    private data class EntryPrefsProjection(
        val unit: AmountUnit,
        val soundOnSave: Boolean,
        val lastSelectedPocketId: Long?,
        val savedEntryCount: Int,
    )

    private data class CoreStreamTuple(
        val prefs: EntryPrefsProjection,
        val pockets: List<PocketWithBalance>,
        val latestTxn: Transaction?,
        val epochDay: Long,
        val session: LockedSessionState,
    )

    private data class InitSnapshot(
        val prefs: AppPreferences,
        val pockets: List<PocketWithBalance>,
        val notes: List<String>,
        val editTxn: Transaction?,
        val repeatTxn: Transaction?,
        val archivedEditingPocket: PocketWithBalance? = null,
    )

    private data class LockedSessionState(
        val savedIds: Set<Long> = emptySet(),
        val lastSessionSavedTxn: Transaction? = null,
        val lockedMode: Boolean = false,
    )

    companion object {
        private const val RECENT_NOTES_LIMIT = 15
        private const val DRAFT_TTL_MILLIS = 10L * 60L * 1000L
        private const val DRAFT_SAVE_DEBOUNCE_MS = 400L
        private const val POST_SAVE_SUBLINE_DURATION_MS = 4_500L
    }
}

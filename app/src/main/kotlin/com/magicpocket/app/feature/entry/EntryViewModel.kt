package com.magicpocket.app.feature.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magicpocket.app.R
import com.magicpocket.app.di.BudgetAlertNotifier
import com.magicpocket.app.di.DogfoodTelemetryHook
import com.magicpocket.app.di.NoOpDogfoodTelemetryHook
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.ui.components.FormatHelpers
import com.magicpocket.app.ui.components.LastSavedDisplay
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.toUiText
import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.logic.CategorySuggester
import com.magicpocket.domain.logic.CheckUnusualAmount
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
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
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.AddTransactionRequest
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.RestoreDeletedTransaction
import com.magicpocket.domain.usecase.ToggleNoSpendDay
import com.magicpocket.domain.usecase.UpdateTransaction
import com.magicpocket.domain.usecase.UpdateTransactionRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class EntryViewModel(
    private val args: EntryRouteArgs,
    @Volatile private var isQuickAddLockedMode: Boolean,
    private val addTransaction: AddTransaction,
    private val updateTransaction: UpdateTransaction,
    private val deleteTransaction: DeleteTransaction,
    private val restoreDeletedTransaction: RestoreDeletedTransaction,
    private val toggleNoSpendDay: ToggleNoSpendDay,
    private val pocketRepository: PocketRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val dayMarkRepository: DayMarkRepository,
    private val preferencesRepository: PreferencesRepository,
    private val categorySuggester: CategorySuggester,
    private val widgetRefreshHook: WidgetRefreshHook,
    private val shortcutRefreshHook: ShortcutRefreshHook,
    private val budgetAlertNotifier: BudgetAlertNotifier,
    private val clock: AppClock,
    private val dogfoodTelemetryHook: DogfoodTelemetryHook = NoOpDogfoodTelemetryHook,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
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

    private var allCategories: List<Category> = emptyList()
    private var editingOriginalOccurredAtMillis: Long? = null
    private var editingOriginalCreatedAtMillis: Long? = null
    private var editingOriginalDate: LocalDate? = null
    private var editingOriginalCategoryId: Long? = null
    private var editingOriginalPocketId: Long? = null
    private var editingOriginalToPocketId: Long? = null
    private var lastSaveAndContinue: Boolean = true

    @Volatile
    private var pendingResetAfterSubmittedSave: Boolean = false
    private var draftSaveJob: Job? = null
    private var clearDraftJob: Job? = null

    @Volatile
    private var draftGeneration: Long = 0L

    @Volatile
    private var draftDirtyInStore: Boolean = false
    private var suggestionJob: Job? = null
    private var unusualCheckJob: Job? = null
    private var postSaveClearJob: Job? = null
    private var cachedTotalCount: Int? = null
    private var cachedHistory60d: List<Transaction>? = null
    private val cachedRecentByCategory = mutableMapOf<Long, List<Transaction>>()
    private var cacheGeneration: Long = 0L
    private var hasObservedBaseline: Boolean = false
    private var lastObservedLatestTxn: Transaction? = null
    private var lastObservedCategories: List<Category>? = null
    private var lastObservedUncategorizedCount: Int = 0
    private val currentDayFlow = MutableStateFlow(initialToday.toEpochDay())
    private val lockedSessionFlow = MutableStateFlow(LockedSessionState(lockedMode = isQuickAddLockedMode))

    @Volatile
    private var latestPrefs = AppPreferences()
    private var initializedInputs = false
    private var userTouchedInputs = false

    init {
        dogfoodTelemetryHook.onEntryScreenOpened()
        observeCoreStreams()
        initializeInputsAndNotes()
    }

    private fun observeCoreStreams() {
        viewModelScope.launch {
            val dayMarksFlow =
                currentDayFlow.flatMapLatest { epochDay ->
                    dayMarkRepository.observeByRange(epochDay, epochDay)
                }

            val prefsProjectionFlow =
                preferencesRepository
                    .observe()
                    .onEach { prefs ->
                        latestPrefs = prefs
                    }.map { prefs ->
                        EntryPrefsProjection(
                            unit = prefs.unit,
                            savedEntryCount = prefs.savedEntryCount,
                            soundOnSave = prefs.soundOnSave,
                            lastSelectedPocketId = prefs.lastSelectedPocketId,
                            categorySuggestionEnabled = prefs.categorySuggestionEnabled,
                            monthlyBudget = prefs.monthlyBudget,
                        )
                    }.distinctUntilChanged()

            val baseStreamsFlow =
                combine(
                    prefsProjectionFlow,
                    pocketRepository.observeActiveWithBalances(),
                    categoryRepository.observeAll(),
                    transactionRepository.observeLatest(),
                    dayMarksFlow,
                ) { prefs, pockets, categories, latestTxn, todayMarks ->
                    CoreSnapshot(
                        prefs = prefs,
                        pockets = pockets,
                        categories = categories,
                        latestTxn = latestTxn,
                        hasNoSpendToday = todayMarks.isNotEmpty(),
                    )
                }

            combine(
                baseStreamsFlow,
                currentDayFlow,
                lockedSessionFlow,
                transactionRepository.observeUncategorizedCount(),
            ) { snap, epochDay, session, uncategorizedCount ->
                CoreStreamTuple(snap, epochDay, session, uncategorizedCount)
            }.collect { (snap, epochDay, session, uncategorizedCount) ->
                allCategories = snap.categories

                val shouldInvalidateCache =
                    hasObservedBaseline &&
                        (
                            snap.latestTxn != lastObservedLatestTxn ||
                                snap.categories != lastObservedCategories ||
                                uncategorizedCount != lastObservedUncategorizedCount
                        )
                if (shouldInvalidateCache) {
                    invalidateSuggestionAndUnusualCaches()
                }
                hasObservedBaseline = true
                lastObservedLatestTxn = snap.latestTxn
                lastObservedCategories = snap.categories
                lastObservedUncategorizedCount = uncategorizedCount

                val (todayStart, todayEnd) = TimeBounds.dayRangeMillis(epochDay, clock.zoneId())
                val current = _uiState.value
                val allowedHiddenCatId = if (current.isEditMode) editingOriginalCategoryId else null
                val tabCategories = filterCategoriesForTab(snap.categories, current.tab, allowedHiddenCatId)
                val resolvedPocketId =
                    if (current.isEditMode && editingOriginalPocketId != null &&
                        current.selectedPocketId == editingOriginalPocketId
                    ) {
                        editingOriginalPocketId
                    } else {
                        resolveSelectedPocketId(
                            current.selectedPocketId,
                            snap.pockets,
                            snap.prefs.lastSelectedPocketId,
                        )
                    }
                val resolvedToPocketId =
                    if (current.tab == TransactionType.TRANSFER) {
                        if (current.isEditMode && editingOriginalToPocketId != null &&
                            current.selectedToPocketId == editingOriginalToPocketId
                        ) {
                            editingOriginalToPocketId
                        } else {
                            resolveToPocketId(current.selectedToPocketId, resolvedPocketId, snap.pockets)
                        }
                    } else {
                        current.selectedToPocketId
                    }

                val sessionTxn =
                    session.lastSessionSavedTxn?.let { saved ->
                        if (snap.latestTxn?.id == saved.id) {
                            snap.latestTxn
                        } else {
                            withContext(ioDispatcher) { transactionRepository.getById(saved.id) }
                        }
                    }

                val lastSaved =
                    buildLastSavedDisplay(
                        latestTxn = snap.latestTxn,
                        sessionLatestTxn = sessionTxn,
                        hasNoSpendToday = snap.hasNoSpendToday,
                        todayEpochDay = epochDay,
                        todayStart = todayStart,
                        todayEnd = todayEnd,
                        categories = snap.categories,
                        pockets = snap.pockets,
                        archivedEditingPocket = current.archivedEditingPocket,
                        saveNonce = current.saveSuccessNonce,
                        sessionState = session,
                    )

                _uiState.update { state ->
                    val nextUnit = if (!initializedInputs) snap.prefs.unit else state.unit
                    state.copy(
                        unit = nextUnit,
                        visibleCategories = tabCategories,
                        activePockets = snap.pockets,
                        selectedPocketId = resolvedPocketId,
                        selectedToPocketId = resolvedToPocketId,
                        lastSavedDisplay = lastSaved,
                        isQuickAddLockedMode = session.lockedMode,
                        showFirstRunPlaceholder = snap.prefs.savedEntryCount == 0 && !state.isEditMode,
                        soundOnSave = snap.prefs.soundOnSave,
                    )
                }

                if (shouldInvalidateCache && initializedInputs && _uiState.value.expression.isNotEmpty()) {
                    refreshSuggestions()
                    refreshUnusualWarning()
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
                    val categories = categoryRepository.observeAll().first()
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
                        categories = categories,
                        notes = notes,
                        editTxn = editTxn,
                        repeatTxn = repeatTxn,
                        archivedEditingPocket = archivedPocket,
                    )
                }

            val prefs = initSnapshot.prefs
            val pockets = initSnapshot.pockets
            val categories = initSnapshot.categories
            val notes = initSnapshot.notes
            val today = TimeBounds.todayDate(clock)

            allCategories = categories
            latestPrefs = prefs
            draftDirtyInStore = prefs.draft != null

            var initialTab = TransactionType.EXPENSE
            var initialExpr = ""
            val initialUnit = prefs.unit
            var initialCatId: Long? = null
            var initialPocketId = resolveSelectedPocketId(null, pockets, prefs.lastSelectedPocketId)
            var initialToPocketId: Long? = null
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
                        initialTab = txn.type
                        initialExpr = expressionFromVnd(txn.amount, initialUnit)
                        initialCatId = txn.categoryId
                        initialPocketId = txn.pocketId
                        initialToPocketId = txn.toPocketId
                        val txnDate = TimeBounds.localDateOf(txn.occurredAtMillis, clock.zoneId())
                        initialDate = txnDate
                        editingOriginalOccurredAtMillis = txn.occurredAtMillis
                        editingOriginalCreatedAtMillis = txn.createdAtMillis
                        editingOriginalDate = txnDate
                        editingOriginalCategoryId = txn.categoryId
                        editingOriginalPocketId = txn.pocketId
                        editingOriginalToPocketId = txn.toPocketId
                        initialNote = txn.note.orEmpty()
                    }
                }

                args.repeatTransactionId != null -> {
                    val txn = initSnapshot.repeatTxn
                    if (txn != null && txn.type != TransactionType.ADJUSTMENT) {
                        initialTab = txn.type
                        initialExpr = expressionFromVnd(txn.amount, initialUnit)
                        initialCatId =
                            txn.categoryId?.takeIf { catId ->
                                categories.any { it.id == catId && !it.isHidden }
                            }
                        initialPocketId = resolveSelectedPocketId(txn.pocketId, pockets, prefs.lastSelectedPocketId)
                        initialToPocketId =
                            txn.toPocketId?.takeIf { toId ->
                                toId != initialPocketId && pockets.any { it.pocket.id == toId }
                            }
                        initialDate = today
                        initialNote = txn.note.orEmpty()
                    }
                }

                hasExplicitPrefill(args) -> {
                    initialTab =
                        when (args.type?.lowercase()) {
                            "income" -> TransactionType.INCOME
                            "transfer" -> TransactionType.TRANSFER
                            else -> TransactionType.EXPENSE
                        }
                    args.amountVnd?.takeIf { it in 1L..Money.MAX_AMOUNT.amountVnd }?.let { amount ->
                        initialExpr = expressionFromVnd(Money(amount), initialUnit)
                    }
                    args.categoryId?.let { catId ->
                        val exists = categories.any { it.id == catId && !it.isHidden }
                        if (exists && (initialTab == TransactionType.EXPENSE || initialTab == TransactionType.INCOME)) {
                            initialCatId = catId
                        }
                    }
                    args.pocketId?.let { pId ->
                        if (pockets.any { it.pocket.id == pId }) {
                            initialPocketId = pId
                        }
                    }
                    args.toPocketId?.let { toId ->
                        if (initialTab == TransactionType.TRANSFER &&
                            toId != initialPocketId &&
                            pockets.any { it.pocket.id == toId }
                        ) {
                            initialToPocketId = toId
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
                        (draft.expression.isNotEmpty() || draft.note.isNotEmpty() || draft.categoryId != null)
                    ) {
                        initialTab =
                            when (draft.tab) {
                                TransactionType.INCOME -> TransactionType.INCOME
                                TransactionType.TRANSFER -> TransactionType.TRANSFER
                                else -> TransactionType.EXPENSE
                            }
                        initialExpr = draft.expression
                        initialCatId =
                            draft.categoryId?.takeIf { catId ->
                                categories.any { it.id == catId && !it.isHidden }
                            }
                        draft.pocketId?.takeIf { id -> pockets.any { it.pocket.id == id } }?.let {
                            initialPocketId = it
                        }
                        draft.toPocketId
                            ?.takeIf { id ->
                                pockets.any { it.pocket.id == id } && id != initialPocketId
                            }?.let {
                                initialToPocketId = it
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

            if (initialTab == TransactionType.TRANSFER && initialToPocketId == null) {
                initialToPocketId = resolveToPocketId(null, initialPocketId, pockets)
            }

            val parsed = AmountParser.parse(initialExpr, initialUnit)

            initializedInputs = true
            _uiState.update { state ->
                if (userTouchedInputs) {
                    val keptTab = state.tab
                    val keptPocketId = state.selectedPocketId ?: initialPocketId
                    val keptToPocketId =
                        if (keptTab == TransactionType.TRANSFER) {
                            state.selectedToPocketId ?: resolveToPocketId(null, keptPocketId, pockets)
                        } else {
                            state.selectedToPocketId
                        }
                    state.copy(
                        visibleCategories =
                            filterCategoriesForTab(
                                categories,
                                keptTab,
                                if (isEditMode) editingOriginalCategoryId else null,
                            ),
                        activePockets = pockets,
                        archivedEditingPocket = initSnapshot.archivedEditingPocket,
                        selectedPocketId = keptPocketId,
                        selectedToPocketId = keptToPocketId,
                        recentNotes = notes,
                        showFirstRunPlaceholder = prefs.savedEntryCount == 0 && !state.isEditMode,
                        soundOnSave = prefs.soundOnSave,
                    )
                } else {
                    state.copy(
                        isEditMode = isEditMode,
                        editingTransactionId = editingId,
                        tab = initialTab,
                        expression = initialExpr,
                        unit = initialUnit,
                        parseResult = parsed,
                        selectedCategoryId = initialCatId,
                        selectedPocketId = initialPocketId,
                        selectedToPocketId = initialToPocketId,
                        selectedDate = initialDate,
                        todayDate = today,
                        note = initialNote,
                        visibleCategories =
                            filterCategoriesForTab(
                                categories,
                                initialTab,
                                if (isEditMode) editingOriginalCategoryId else null,
                            ),
                        activePockets = pockets,
                        archivedEditingPocket = initSnapshot.archivedEditingPocket,
                        recentNotes = notes,
                        showFirstRunPlaceholder = prefs.savedEntryCount == 0 && !isEditMode,
                        soundOnSave = prefs.soundOnSave,
                    )
                }
            }

            refreshSuggestions()
            refreshUnusualWarning()
        }
    }

    fun onEvent(event: EntryEvent) {
        when (event) {
            is EntryEvent.SelectTab -> {
                handleSelectTab(event.tab)
            }

            is EntryEvent.OnKeypadToken -> {
                handleKeypadToken(event.token)
            }

            EntryEvent.ToggleUnit -> {
                handleToggleUnit()
            }

            is EntryEvent.SelectCategory -> {
                handleSelectCategory(event.categoryId)
            }

            is EntryEvent.SelectDate -> {
                handleSelectDate(event.date)
            }

            EntryEvent.ToggleDateChips -> {
                _uiState.update { it.copy(showDateChips = !it.showDateChips) }
            }

            is EntryEvent.OpenPocketSheet -> {
                _uiState.update {
                    if (event.forTarget) {
                        it.copy(showToPocketSheet = true, showPocketSheet = false)
                    } else {
                        it.copy(showPocketSheet = true, showToPocketSheet = false)
                    }
                }
            }

            EntryEvent.ClosePocketSheet -> {
                _uiState.update { it.copy(showPocketSheet = false, showToPocketSheet = false) }
            }

            is EntryEvent.SelectPocket -> {
                handleSelectPocket(event.pocketId)
            }

            is EntryEvent.SelectToPocket -> {
                handleSelectToPocket(event.pocketId)
            }

            EntryEvent.SwapTransferPockets -> {
                handleSwapTransferPockets()
            }

            EntryEvent.OpenAllCategoriesSheet -> {
                _uiState.update { it.copy(showAllCategoriesSheet = true) }
            }

            EntryEvent.CloseAllCategoriesSheet -> {
                _uiState.update { it.copy(showAllCategoriesSheet = false) }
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

            is EntryEvent.Save -> {
                handleSave(event.saveAndContinue)
            }

            EntryEvent.RetrySave -> {
                handleSave(lastSaveAndContinue)
            }

            EntryEvent.MarkNoSpend -> {
                handleMarkNoSpend()
            }

            EntryEvent.UndoNoSpend -> {
                handleUndoNoSpend()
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

    private fun handleSelectTab(tab: TransactionType) {
        if (tab == TransactionType.ADJUSTMENT) return
        userTouchedInputs = true
        consumePendingResetIfSaving()
        syncCurrentDay()
        _uiState.update { state ->
            val allowedHiddenCatId = if (state.isEditMode) editingOriginalCategoryId else null
            val nextCategories = filterCategoriesForTab(allCategories, tab, allowedHiddenCatId)
            val nextCategoryId =
                if (tab == TransactionType.TRANSFER) {
                    null
                } else {
                    state.selectedCategoryId?.takeIf { id -> nextCategories.any { it.id == id } }
                }
            val nextToPocketId =
                if (tab == TransactionType.TRANSFER) {
                    resolveToPocketId(state.selectedToPocketId, state.selectedPocketId, state.activePockets)
                } else {
                    state.selectedToPocketId
                }
            state.copy(
                tab = tab,
                visibleCategories = nextCategories,
                selectedCategoryId = nextCategoryId,
                selectedToPocketId = nextToPocketId,
                saveError = null,
            )
        }
        scheduleDraftSave()
        refreshSuggestions()
        refreshUnusualWarning()
    }

    private fun handleKeypadToken(token: KeypadToken) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        syncCurrentDay()
        _uiState.update { state ->
            val nextExpr = AmountParser.appendToken(state.expression, token, state.unit)
            val parsed = AmountParser.parse(nextExpr, state.unit)
            state.copy(
                expression = nextExpr,
                parseResult = parsed,
                saveError = null,
                postSaveSubline = null,
            )
        }
        scheduleDraftSave()
        refreshSuggestions()
        refreshUnusualWarning()
    }

    private fun handleToggleUnit() {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        val current = _uiState.value
        val nextUnit = if (current.unit == AmountUnit.K) AmountUnit.D else AmountUnit.K
        val sanitizedExpr = AmountParser.sanitizeOnUnitSwitch(current.expression, nextUnit)
        val parsed = AmountParser.parse(sanitizedExpr, nextUnit)

        _uiState.update {
            it.copy(
                unit = nextUnit,
                expression = sanitizedExpr,
                parseResult = parsed,
                saveError = null,
            )
        }

        viewModelScope.launch(ioDispatcher) {
            preferencesRepository.update { it.copy(unit = nextUnit) }
        }
        scheduleDraftSave()
        refreshSuggestions()
        refreshUnusualWarning()
    }

    private fun handleSelectCategory(categoryId: Long?) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        _uiState.update { state ->
            val toggled =
                if (categoryId != null && state.selectedCategoryId == categoryId) {
                    null
                } else {
                    categoryId
                }
            state.copy(
                selectedCategoryId = toggled,
                showAllCategoriesSheet = false,
                saveError = null,
            )
        }
        scheduleDraftSave()
        refreshUnusualWarning()
    }

    private fun handleSelectDate(date: LocalDate) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        _uiState.update { it.copy(selectedDate = date, saveError = null) }
    }

    private fun handleSelectPocket(pocketId: Long) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        _uiState.update { state ->
            val nextToPocket =
                if (state.tab == TransactionType.TRANSFER && state.selectedToPocketId == pocketId) {
                    resolveToPocketId(null, pocketId, state.activePockets)
                } else {
                    state.selectedToPocketId
                }
            state.copy(
                selectedPocketId = pocketId,
                selectedToPocketId = nextToPocket,
                showPocketSheet = false,
                saveError = null,
            )
        }
        scheduleDraftSave()
    }

    private fun handleSelectToPocket(pocketId: Long) {
        userTouchedInputs = true
        consumePendingResetIfSaving()
        _uiState.update { state ->
            state.copy(
                selectedToPocketId = pocketId,
                showToPocketSheet = false,
                saveError = null,
            )
        }
        scheduleDraftSave()
    }

    private fun handleSwapTransferPockets() {
        val state = _uiState.value
        val fromId = state.selectedPocketId ?: return
        val toId = state.selectedToPocketId ?: return
        if (state.tab != TransactionType.TRANSFER || fromId == toId) return
        userTouchedInputs = true
        consumePendingResetIfSaving()
        _uiState.update {
            it.copy(
                selectedPocketId = toId,
                selectedToPocketId = fromId,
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
        refreshSuggestions()
    }

    private fun handleSave(saveAndContinue: Boolean) {
        if (_uiState.value.isSaving) return
        syncCurrentDay()
        val state = _uiState.value
        val valid = state.parseResult as? AmountParseResult.Valid ?: return
        val pocketId = state.selectedPocketId ?: return
        if (state.tab == TransactionType.TRANSFER &&
            (state.selectedToPocketId == null || state.selectedToPocketId == pocketId)
        ) {
            return
        }

        lastSaveAndContinue = saveAndContinue
        _uiState.update { it.copy(isSaving = true, saveError = null) }

        viewModelScope.launch {
            val categoryId =
                if (state.tab == TransactionType.TRANSFER) null else state.selectedCategoryId
            val toPocketId =
                if (state.tab == TransactionType.TRANSFER) state.selectedToPocketId else null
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
                                type = state.tab,
                                amount = valid.amount,
                                categoryId = categoryId,
                                pocketId = pocketId,
                                toPocketId = toPocketId,
                                note = note,
                                occurredAtMillis = occurredAtMillis,
                            ),
                        )
                    }
                when (result) {
                    is AppResult.Success -> {
                        val updated = result.value
                        invalidateSuggestionAndUnusualCaches()
                        dogfoodTelemetryHook.onTransactionSaved(
                            isEdit = true,
                            originalCreatedAtMillis = editingOriginalCreatedAtMillis,
                        )
                        _uiState.update { it.copy(isSaving = false) }
                        launchPostSaveSideEffects(
                            crossedBudgetThreshold = updated.crossedBudgetThreshold,
                            monthlyBudget = latestPrefs.monthlyBudget,
                        )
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
                val submittedExpression = state.expression
                val submittedCategoryId = state.selectedCategoryId
                val submittedNote = state.note
                pendingResetAfterSubmittedSave = saveAndContinue
                val occurredAtMillis = TimeBounds.occurredAtForDate(state.selectedDate, clock)
                val result =
                    withContext(ioDispatcher) {
                        addTransaction(
                            AddTransactionRequest(
                                type = state.tab,
                                amount = valid.amount,
                                categoryId = categoryId,
                                pocketId = pocketId,
                                toPocketId = toPocketId,
                                note = note,
                                occurredAtMillis = occurredAtMillis,
                            ),
                        )
                    }
                when (result) {
                    is AppResult.Success -> {
                        val added = result.value
                        val startedNextEntry = saveAndContinue && !pendingResetAfterSubmittedSave
                        pendingResetAfterSubmittedSave = false
                        invalidateSuggestionAndUnusualCaches()
                        draftSaveJob?.cancel()
                        dogfoodTelemetryHook.onTransactionSaved(
                            isEdit = false,
                            originalCreatedAtMillis = null,
                        )
                        lockedSessionFlow.update {
                            it.copy(
                                savedIds = it.savedIds + added.transaction.id,
                                lastSessionSavedTxn = added.transaction,
                            )
                        }
                        val animCompact = MoneyFormatter.formatCompact(added.transaction.amount)

                        _uiState.update { current ->
                            val keepExpr = startedNextEntry || current.expression != submittedExpression
                            val keepCat = startedNextEntry || current.selectedCategoryId != submittedCategoryId
                            val keepNote = startedNextEntry || current.note != submittedNote
                            current.copy(
                                isSaving = false,
                                expression = if (saveAndContinue && !keepExpr) "" else current.expression,
                                parseResult =
                                    if (saveAndContinue && !keepExpr) AmountParseResult.Empty else current.parseResult,
                                selectedCategoryId =
                                    if (saveAndContinue && !keepCat) null else current.selectedCategoryId,
                                note = if (saveAndContinue && !keepNote) "" else current.note,
                                showUnusualWarning =
                                    if (startedNextEntry || keepExpr ||
                                        keepCat
                                    ) {
                                        current.showUnusualWarning
                                    } else {
                                        false
                                    },
                                suggestedCategoryIds =
                                    if (startedNextEntry || keepExpr ||
                                        keepNote
                                    ) {
                                        current.suggestedCategoryIds
                                    } else {
                                        emptySet()
                                    },
                                saveSuccessNonce = current.saveSuccessNonce + 1,
                                lastSavedAnimationText = animCompact,
                                saveError = null,
                            )
                        }

                        launchClearDraftIfNeeded()
                        launchPostSaveSideEffects(
                            crossedBudgetThreshold = added.crossedBudgetThreshold,
                            monthlyBudget = latestPrefs.monthlyBudget,
                        )
                        if (saveAndContinue) {
                            launchPostSaveSublineAndNotes(
                                isExpense = added.transaction.type == TransactionType.EXPENSE,
                                savedDate = state.selectedDate,
                            )
                        }

                        _effects.emit(EntryEffect.PlaySaveFeedback(state.soundOnSave))
                        if (!saveAndContinue) {
                            _effects.emit(EntryEffect.NavigateToHistory)
                        }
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
                expression = "",
                parseResult = AmountParseResult.Empty,
                selectedCategoryId = null,
                note = "",
                showUnusualWarning = false,
                suggestedCategoryIds = emptySet(),
                saveError = null,
                postSaveSubline = null,
            )
        }
    }

    private fun handleMarkNoSpend() {
        syncCurrentDay()
        viewModelScope.launch {
            when (val res = withContext(ioDispatcher) { toggleNoSpendDay.markNoSpend() }) {
                is AppResult.Success -> {
                    lockedSessionFlow.update { it.copy(markedNoSpend = true) }
                    viewModelScope.launch(ioDispatcher + NonCancellable) {
                        widgetRefreshHook.refresh()
                    }
                    _effects.emit(EntryEffect.PlaySaveFeedback(_uiState.value.soundOnSave))
                }

                is AppResult.Failure -> {
                    _effects.emit(EntryEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleUndoNoSpend() {
        syncCurrentDay()
        viewModelScope.launch {
            val todayEpochDay = TimeBounds.todayEpochDay(clock)
            when (val res = withContext(ioDispatcher) { dayMarkRepository.delete(todayEpochDay) }) {
                is AppResult.Success -> {
                    lockedSessionFlow.update { it.copy(markedNoSpend = false) }
                    viewModelScope.launch(ioDispatcher + NonCancellable) {
                        widgetRefreshHook.refresh()
                    }
                }

                is AppResult.Failure -> {
                    _effects.emit(EntryEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleUndoLastTransaction(transaction: Transaction) {
        viewModelScope.launch {
            when (val res = withContext(ioDispatcher) { deleteTransaction(transaction.id) }) {
                is AppResult.Success -> {
                    invalidateSuggestionAndUnusualCaches()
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
                    if (state.expression.isEmpty() &&
                        state.note.isEmpty() &&
                        state.selectedCategoryId == null
                    ) {
                        null
                    } else {
                        EntryDraft(
                            expression = state.expression,
                            tab = state.tab,
                            categoryId = state.selectedCategoryId,
                            pocketId = state.selectedPocketId,
                            toPocketId = state.selectedToPocketId,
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

    private fun launchPostSaveSideEffects(
        crossedBudgetThreshold: Int?,
        monthlyBudget: Money?,
    ) {
        viewModelScope.launch(ioDispatcher + NonCancellable) {
            if (crossedBudgetThreshold != null && monthlyBudget != null) {
                notifyBudgetIfCrossed(crossedBudgetThreshold, monthlyBudget)
            }
            widgetRefreshHook.refresh()
            shortcutRefreshHook.refreshDynamicShortcuts()
        }
    }

    private fun launchPostSaveSublineAndNotes(
        isExpense: Boolean,
        savedDate: LocalDate,
    ) {
        viewModelScope.launch {
            val (updatedNotes, subline) =
                withContext(ioDispatcher) {
                    val notes =
                        if (isQuickAddLockedMode) {
                            emptyList()
                        } else {
                            transactionRepository.getAllNotes(RECENT_NOTES_LIMIT)
                        }
                    val line =
                        when {
                            isQuickAddLockedMode -> null
                            savedDate != TimeBounds.todayDate(clock) -> buildOtherDatePostSaveSubline(savedDate)
                            isExpense -> buildPostSaveSubline()
                            else -> null
                        }
                    notes to line
                }
            _uiState.update { current ->
                current.copy(
                    recentNotes = updatedNotes,
                    postSaveSubline = if (current.expression.isEmpty()) subline else current.postSaveSubline,
                )
            }
            if (subline != null && _uiState.value.expression.isEmpty()) {
                schedulePostSaveSublineClear()
            }
        }
    }

    private fun invalidateSuggestionAndUnusualCaches() {
        cacheGeneration++
        suggestionJob?.cancel()
        unusualCheckJob?.cancel()
        cachedTotalCount = null
        cachedHistory60d = null
        cachedRecentByCategory.clear()
    }

    fun setQuickAddLockedMode(locked: Boolean) {
        if (isQuickAddLockedMode == locked) return
        isQuickAddLockedMode = locked
        lockedSessionFlow.update { it.copy(lockedMode = locked) }
        _uiState.update { current ->
            current.copy(
                isQuickAddLockedMode = locked,
                recentNotes = if (locked) emptyList() else current.recentNotes,
            )
        }
        if (!locked) {
            viewModelScope.launch {
                val notes = withContext(ioDispatcher) { transactionRepository.getAllNotes(RECENT_NOTES_LIMIT) }
                if (!isQuickAddLockedMode) {
                    _uiState.update { it.copy(recentNotes = notes) }
                }
            }
        }
    }

    private fun refreshSuggestions() {
        suggestionJob?.cancel()
        val state = _uiState.value
        if (!latestPrefs.categorySuggestionEnabled ||
            (state.tab != TransactionType.EXPENSE && state.tab != TransactionType.INCOME)
        ) {
            if (state.suggestedCategoryIds.isNotEmpty()) {
                _uiState.update { it.copy(suggestedCategoryIds = emptySet()) }
            }
            return
        }

        val tab = state.tab
        val visibleCategories = state.visibleCategories
        val amount = (state.parseResult as? AmountParseResult.Valid)?.amount
        val note = state.note
        val gen = cacheGeneration

        suggestionJob =
            viewModelScope.launch {
                val now = clock.nowMillis()
                val zoneId = clock.zoneId()
                val (totalCount, history) =
                    if (cachedTotalCount != null && cachedHistory60d != null) {
                        cachedTotalCount!! to cachedHistory60d!!
                    } else {
                        val lookbackStart = now - 60L * 86_400_000L
                        val loaded =
                            withContext(ioDispatcher) {
                                val count = transactionRepository.countAll()
                                val txns = transactionRepository.getPeriodTransactions(lookbackStart, now + 86_400_000L)
                                count to txns
                            }
                        if (gen != cacheGeneration) return@launch
                        cachedTotalCount = loaded.first
                        cachedHistory60d = loaded.second
                        loaded
                    }

                val suggested =
                    withContext(defaultDispatcher) {
                        categorySuggester.suggest(
                            transactionType = tab,
                            visibleCategories = visibleCategories,
                            allTransactionsCount = totalCount,
                            historicalTransactions = history,
                            amount = amount,
                            note = note,
                            nowMillis = now,
                            zoneId = zoneId,
                        )
                    }
                if (gen != cacheGeneration) return@launch
                _uiState.update { it.copy(suggestedCategoryIds = suggested.toSet()) }
            }
    }

    private fun refreshUnusualWarning() {
        unusualCheckJob?.cancel()
        val state = _uiState.value
        val catId = state.selectedCategoryId
        val amount = (state.parseResult as? AmountParseResult.Valid)?.amount
        if (state.tab != TransactionType.EXPENSE || catId == null || amount == null) {
            if (state.showUnusualWarning) {
                _uiState.update { it.copy(showUnusualWarning = false) }
            }
            return
        }

        val gen = cacheGeneration
        unusualCheckJob =
            viewModelScope.launch {
                val recentForCat =
                    cachedRecentByCategory[catId]
                        ?: withContext(ioDispatcher) {
                            transactionRepository.getRecentForCategory(catId, CheckUnusualAmount.SAMPLE_WINDOW)
                        }.also { fetched ->
                            if (gen == cacheGeneration) {
                                cachedRecentByCategory[catId] = fetched
                            }
                        }
                if (gen != cacheGeneration) return@launch
                val unusual =
                    withContext(defaultDispatcher) {
                        CheckUnusualAmount.isUnusual(amount, recentForCat)
                    }
                if (gen != cacheGeneration) return@launch
                _uiState.update { it.copy(showUnusualWarning = unusual) }
            }
    }

    private suspend fun notifyBudgetIfCrossed(
        threshold: Int,
        budget: Money,
    ) {
        val zoneId = clock.zoneId()
        val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), zoneId)
        val (start, end) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
        val spent = transactionRepository.getPeriodTotals(start, end).expense
        budgetAlertNotifier.notifyBudgetThreshold(
            thresholdPercent = threshold,
            spent = spent,
            budget = budget,
        )
    }

    private fun buildOtherDatePostSaveSubline(savedDate: LocalDate): UiText {
        val today = TimeBounds.todayDate(clock)
        val diff = today.toEpochDay() - savedDate.toEpochDay()
        return when (diff) {
            1L -> {
                UiText.StringResource(R.string.post_save_yesterday)
            }

            2L -> {
                UiText.StringResource(R.string.post_save_day_before)
            }

            else -> {
                UiText.StringResource(
                    R.string.post_save_other_date_format,
                    FormatHelpers.formatDateOnly(savedDate, today),
                )
            }
        }
    }

    private suspend fun buildPostSaveSubline(): UiText {
        val zoneId = clock.zoneId()
        val now = clock.nowMillis()
        val today = TimeBounds.todayDate(clock)
        val (dayStart, dayEnd) = TimeBounds.dayRangeMillis(today.toEpochDay(), zoneId)
        val todayExpense = transactionRepository.getPeriodTotals(dayStart, dayEnd).expense
        val todayCompact = MoneyFormatter.formatCompact(todayExpense)

        val budget = latestPrefs.monthlyBudget?.takeIf { it.isPositive }
        if (budget == null) {
            return UiText.StringResource(R.string.post_save_today_spent_format, todayCompact)
        }

        val currentMonth = TimeBounds.yearMonthOf(now, zoneId)
        val (monthStart, monthEnd) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
        val monthExpense = transactionRepository.getPeriodTotals(monthStart, monthEnd).expense
        val status = BudgetEvaluator.computeBudgetStatus(budget, monthExpense, currentMonth, today)

        return if (status.overspentAmount != null && status.overspentAmount!!.isPositive) {
            UiText.StringResource(
                R.string.post_save_today_overspent_format,
                todayCompact,
                MoneyFormatter.formatCompact(status.overspentAmount!!),
            )
        } else if (status.dailyAllowance != null) {
            UiText.StringResource(
                R.string.post_save_today_with_daily_format,
                todayCompact,
                MoneyFormatter.formatCompact(status.dailyAllowance!!),
            )
        } else {
            UiText.StringResource(R.string.post_save_today_spent_format, todayCompact)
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
            lockedSessionFlow.value = LockedSessionState()
            invalidateSuggestionAndUnusualCaches()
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
        hasNoSpendToday: Boolean,
        todayEpochDay: Long,
        todayStart: Long,
        todayEnd: Long,
        categories: List<Category>,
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
            val catName =
                visibleLatest.categoryId
                    ?.let { id -> categories.firstOrNull { it.id == id }?.name }
                    ?: ""
            val pocketName =
                allLookupPockets
                    .firstOrNull { it.pocket.id == visibleLatest.pocketId }
                    ?.pocket
                    ?.name
                    .orEmpty()
            val toPocketName =
                visibleLatest.toPocketId?.let { id ->
                    allLookupPockets.firstOrNull { it.pocket.id == id }?.pocket?.name
                }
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
                categoryName = catName,
                pocketName = pocketName,
                toPocketName = toPocketName,
                saveNonce = saveNonce,
                dateLabel = dateLabel,
            )
        }
        if (hasNoSpendToday && (!isQuickAddLockedMode || sessionState.markedNoSpend)) {
            return LastSavedDisplay.NoSpendToday
        }
        return LastSavedDisplay.EmptyToday
    }

    private fun filterCategoriesForTab(
        categories: List<Category>,
        tab: TransactionType,
        allowedHiddenCategoryId: Long? = null,
    ): List<Category> {
        val expectedKind =
            when (tab) {
                TransactionType.INCOME -> CategoryKind.INCOME
                TransactionType.EXPENSE -> CategoryKind.EXPENSE
                TransactionType.TRANSFER, TransactionType.ADJUSTMENT -> return emptyList()
            }
        return categories
            .filter { (!it.isHidden || it.id == allowedHiddenCategoryId) && it.kind == expectedKind }
            .sortedBy { it.sortOrder }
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

    private fun resolveToPocketId(
        currentToId: Long?,
        fromId: Long?,
        pockets: List<PocketWithBalance>,
    ): Long? {
        if (currentToId != null && currentToId != fromId && pockets.any { it.pocket.id == currentToId }) {
            return currentToId
        }
        return pockets.firstOrNull { it.pocket.id != fromId }?.pocket?.id
    }

    private fun hasExplicitPrefill(args: EntryRouteArgs): Boolean =
        args.type != null ||
            args.amountVnd != null ||
            args.categoryId != null ||
            args.pocketId != null ||
            args.toPocketId != null ||
            args.dateEpochDay != null ||
            args.note != null

    private fun expressionFromVnd(
        money: Money,
        unit: AmountUnit,
    ): String {
        val absVnd = kotlin.math.abs(money.amountVnd)
        if (absVnd == 0L) return ""
        return when (unit) {
            AmountUnit.D -> {
                absVnd.toString()
            }

            AmountUnit.K -> {
                val scaled =
                    BigDecimal(absVnd)
                        .divide(BigDecimal(1_000L))
                        .stripTrailingZeros()
                if (scaled.scale() <= 0) {
                    scaled.toBigInteger().toString()
                } else {
                    scaled.toPlainString()
                }
            }
        }
    }

    private data class EntryPrefsProjection(
        val unit: AmountUnit,
        val savedEntryCount: Int,
        val soundOnSave: Boolean,
        val lastSelectedPocketId: Long?,
        val categorySuggestionEnabled: Boolean,
        val monthlyBudget: Money?,
    )

    private data class CoreSnapshot(
        val prefs: EntryPrefsProjection,
        val pockets: List<PocketWithBalance>,
        val categories: List<Category>,
        val latestTxn: Transaction?,
        val hasNoSpendToday: Boolean,
    )

    private data class CoreStreamTuple(
        val snap: CoreSnapshot,
        val epochDay: Long,
        val session: LockedSessionState,
        val uncategorizedCount: Int,
    )

    private data class InitSnapshot(
        val prefs: AppPreferences,
        val pockets: List<PocketWithBalance>,
        val categories: List<Category>,
        val notes: List<String>,
        val editTxn: Transaction?,
        val repeatTxn: Transaction?,
        val archivedEditingPocket: PocketWithBalance? = null,
    )

    private data class LockedSessionState(
        val savedIds: Set<Long> = emptySet(),
        val markedNoSpend: Boolean = false,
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

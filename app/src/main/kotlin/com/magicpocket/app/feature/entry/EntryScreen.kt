package com.magicpocket.app.feature.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.AmountDisplay
import com.magicpocket.app.ui.components.AmountKeypad
import com.magicpocket.app.ui.components.AppHapticType
import com.magicpocket.app.ui.components.CategoryChip
import com.magicpocket.app.ui.components.CategoryIcons
import com.magicpocket.app.ui.components.DateChipsRow
import com.magicpocket.app.ui.components.FormatHelpers
import com.magicpocket.app.ui.components.LastSavedLine
import com.magicpocket.app.ui.components.PocketSheet
import com.magicpocket.app.ui.components.SaveSoundPlayer
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.components.rememberAppHapticPerformer
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.KeypadToken
import com.magicpocket.domain.parser.NoteNormalizer
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun EntryScreen(
    viewModel: EntryViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenSettings: () -> Unit,
    onOpenPockets: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateBack: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = rememberAppHapticPerformer()

    val onMarkNoSpend = remember(viewModel) { { viewModel.onEvent(EntryEvent.MarkNoSpend) } }
    val onUndoNoSpend = remember(viewModel) { { viewModel.onEvent(EntryEvent.UndoNoSpend) } }
    val onEditLastTransaction =
        remember(viewModel) { { id: Long -> viewModel.onEvent(EntryEvent.EditLastTransaction(id)) } }
    val onUndoLastTransaction =
        remember(viewModel) { { tx: Transaction -> viewModel.onEvent(EntryEvent.UndoLastTransaction(tx)) } }
    val onSelectTab =
        remember(viewModel) { { tab: TransactionType -> viewModel.onEvent(EntryEvent.SelectTab(tab)) } }
    val onSaveAndOpenHistory =
        remember(viewModel) { { viewModel.onEvent(EntryEvent.Save(saveAndContinue = false)) } }
    val onCancelEdit = remember(viewModel) { { viewModel.onEvent(EntryEvent.CancelEdit) } }
    val onToggleUnit = remember(viewModel) { { viewModel.onEvent(EntryEvent.ToggleUnit) } }
    val onPickSourcePocket =
        remember(viewModel) { { viewModel.onEvent(EntryEvent.OpenPocketSheet(forTarget = false)) } }
    val onPickTargetPocket =
        remember(viewModel) { { viewModel.onEvent(EntryEvent.OpenPocketSheet(forTarget = true)) } }
    val onSwapPockets =
        remember(viewModel) { { viewModel.onEvent(EntryEvent.SwapTransferPockets) } }
    val onSelectCategory =
        remember(viewModel) { { categoryId: Long? -> viewModel.onEvent(EntryEvent.SelectCategory(categoryId)) } }
    val onOpenMoreCategories =
        remember(viewModel) { { viewModel.onEvent(EntryEvent.OpenAllCategoriesSheet) } }
    val onToggleDate = remember(viewModel) { { viewModel.onEvent(EntryEvent.ToggleDateChips) } }
    val onOpenNote = remember(viewModel) { { viewModel.onEvent(EntryEvent.OpenNoteSheet) } }
    val onSelectDate =
        remember(viewModel) { { date: LocalDate -> viewModel.onEvent(EntryEvent.SelectDate(date)) } }
    val onRetrySave = remember(viewModel) { { viewModel.onEvent(EntryEvent.RetrySave) } }
    val onKeypadToken =
        remember(viewModel) { { token: KeypadToken -> viewModel.onEvent(EntryEvent.OnKeypadToken(token)) } }
    val onKeypadSaveClick =
        remember(viewModel, state.isEditMode) {
            { viewModel.onEvent(EntryEvent.Save(saveAndContinue = !state.isEditMode)) }
        }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is EntryEffect.PlaySaveFeedback -> {
                    haptic.perform(AppHapticType.CONFIRM_SAVE)
                    SaveSoundPlayer.playIfEnabled(effect.soundOnSave)
                }

                is EntryEffect.ShowMessage -> {
                    val message = effect.message.asString(context)
                    launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(message)
                    }
                }

                EntryEffect.NavigateBackAfterEdit -> {
                    onNavigateBack()
                }

                EntryEffect.NavigateToHistory -> {
                    onNavigateToHistory()
                }

                is EntryEffect.NavigateToEditTransaction -> {
                    onEditTransaction(effect.transactionId)
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!state.isEditMode) {
                        LastSavedLine(
                            display = state.lastSavedDisplay,
                            onMarkNoSpend = onMarkNoSpend,
                            onUndoNoSpend = onUndoNoSpend,
                            onEditLastTransaction = onEditLastTransaction,
                            onUndoLastTransaction = onUndoLastTransaction,
                            allowEdit = !state.isQuickAddLockedMode,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }

                    EntryHeaderRow(
                        isEditMode = state.isEditMode,
                        selectedTab = state.tab,
                        isQuickAddLockedMode = state.isQuickAddLockedMode,
                        canSave = state.canSave,
                        onSelectTab = onSelectTab,
                        onSaveAndOpenHistory = onSaveAndOpenHistory,
                        onOpenSettings = onOpenSettings,
                        onCancelEdit = onCancelEdit,
                    )

                    if (state.isQuickAddLockedMode) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier =
                                Modifier
                                    .padding(horizontal = 16.dp)
                                    .fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_lock),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.entry_locked_mode_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AmountDisplay(
                        expression = state.expression,
                        unit = state.unit,
                        parseResult = state.parseResult,
                        showFirstRunPlaceholder = state.showFirstRunPlaceholder,
                        showUnusualWarning = state.showUnusualWarning,
                        postSaveSubline = state.postSaveSubline,
                        onToggleUnit = onToggleUnit,
                        saveSuccessNonce = state.saveSuccessNonce,
                        lastSavedAnimationText = state.lastSavedAnimationText,
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val selectedPocket = state.selectedPocket
                    val selectedToPocket = state.selectedToPocket
                    if (state.tab == TransactionType.TRANSFER) {
                        TransferPocketSelector(
                            fromPocketName =
                                selectedPocket
                                    ?.pocket
                                    ?.name
                                    .orEmpty(),
                            fromPocketKind = selectedPocket?.pocket?.kind ?: PocketKind.CASH,
                            toPocketName =
                                selectedToPocket
                                    ?.pocket
                                    ?.name
                                    .orEmpty(),
                            toPocketKind = selectedToPocket?.pocket?.kind ?: PocketKind.BANK,
                            isSamePocket =
                                state.selectedPocketId != null &&
                                    state.selectedPocketId == state.selectedToPocketId,
                            canSwap =
                                state.selectedPocketId != null &&
                                    state.selectedToPocketId != null &&
                                    state.selectedPocketId != state.selectedToPocketId,
                            onPickSource = onPickSourcePocket,
                            onPickTarget = onPickTargetPocket,
                            onSwap = onSwapPockets,
                        )
                    } else {
                        CategoryGridSection(
                            categories = state.visibleCategories,
                            selectedCategoryId = state.selectedCategoryId,
                            suggestedCategoryIds = state.suggestedCategoryIds,
                            onSelectCategory = onSelectCategory,
                            onOpenMore = onOpenMoreCategories,
                        )
                    }

                    CompactContextRow(
                        selectedDate = state.selectedDate,
                        todayDate = state.todayDate,
                        showDateChips = state.showDateChips,
                        tab = state.tab,
                        selectedPocketName = selectedPocket?.pocket?.name.orEmpty(),
                        selectedPocketKind = selectedPocket?.pocket?.kind ?: PocketKind.CASH,
                        note = state.note,
                        onToggleDate = onToggleDate,
                        onOpenPocket = onPickSourcePocket,
                        onOpenNote = onOpenNote,
                    )

                    AnimatedVisibility(visible = state.showDateChips) {
                        DateChipsRow(
                            selectedDate = state.selectedDate,
                            todayDate = state.todayDate,
                            onSelectDate = onSelectDate,
                        )
                    }

                    state.saveError?.let { err ->
                        val isGenericDbError =
                            (err as? UiText.StringResource)?.resId == R.string.error_generic_db
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text =
                                        if (isGenericDbError) {
                                            stringResource(R.string.save_error_inline)
                                        } else {
                                            err.asString()
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onRetrySave,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    }
                }
            }
        }

        val saveLabel =
            if (state.isEditMode) {
                stringResource(R.string.btn_save_changes)
            } else {
                stringResource(R.string.btn_save_and_next)
            }
        AmountKeypad(
            unit = state.unit,
            saveEnabled = state.canSave,
            saveButtonLabel = saveLabel,
            isSaving = state.isSaving,
            onToken = onKeypadToken,
            onSaveClick = onKeypadSaveClick,
        )
    }

    if (state.showPocketSheet) {
        PocketSheet(
            title =
                if (state.tab == TransactionType.TRANSFER) {
                    stringResource(R.string.pocket_select_source_title)
                } else {
                    stringResource(R.string.pocket_select_title)
                },
            pockets = state.activePockets,
            selectedPocketId = state.selectedPocketId,
            hideBalances = state.isQuickAddLockedMode,
            showManageAction = !state.isQuickAddLockedMode,
            onSelectPocket = { viewModel.onEvent(EntryEvent.SelectPocket(it)) },
            onManagePockets = onOpenPockets,
            onDismiss = { viewModel.onEvent(EntryEvent.ClosePocketSheet) },
        )
    }

    if (state.showToPocketSheet) {
        PocketSheet(
            title = stringResource(R.string.pocket_select_target_title),
            pockets = state.activePockets.filter { it.pocket.id != state.selectedPocketId },
            selectedPocketId = state.selectedToPocketId,
            hideBalances = state.isQuickAddLockedMode,
            showManageAction = !state.isQuickAddLockedMode,
            onSelectPocket = { viewModel.onEvent(EntryEvent.SelectToPocket(it)) },
            onManagePockets = onOpenPockets,
            onDismiss = { viewModel.onEvent(EntryEvent.ClosePocketSheet) },
        )
    }

    if (state.showAllCategoriesSheet) {
        AllCategoriesSheet(
            categories = state.visibleCategories,
            selectedCategoryId = state.selectedCategoryId,
            suggestedCategoryIds = state.suggestedCategoryIds,
            onSelectCategory = { viewModel.onEvent(EntryEvent.SelectCategory(it)) },
            onDismiss = { viewModel.onEvent(EntryEvent.CloseAllCategoriesSheet) },
        )
    }

    if (state.showNoteSheet) {
        NoteEditorSheet(
            initialNote = state.note,
            recentNotes = state.recentNotes,
            onConfirm = { note ->
                viewModel.onEvent(EntryEvent.UpdateNote(note))
                viewModel.onEvent(EntryEvent.CloseNoteSheet)
            },
            onDismiss = { viewModel.onEvent(EntryEvent.CloseNoteSheet) },
        )
    }
}

@Composable
private fun EntryHeaderRow(
    isEditMode: Boolean,
    selectedTab: TransactionType,
    isQuickAddLockedMode: Boolean,
    canSave: Boolean,
    onSelectTab: (TransactionType) -> Unit,
    onSaveAndOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    val isLargeFont = LocalDensity.current.fontScale >= 1.35f
    if (isEditMode) {
        val editTitle =
            when (selectedTab) {
                TransactionType.INCOME -> stringResource(R.string.entry_edit_income_title)
                TransactionType.TRANSFER -> stringResource(R.string.entry_edit_transfer_title)
                TransactionType.EXPENSE, TransactionType.ADJUSTMENT -> stringResource(R.string.entry_edit_expense_title)
            }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onCancelEdit,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = stringResource(R.string.btn_cancel_edit),
                )
            }
            Text(
                text = editTitle,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onCancelEdit,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(stringResource(R.string.btn_cancel_edit))
            }
        }
    } else if (isLargeFont) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EntryTabSegmentedRow(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!isQuickAddLockedMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canSave) {
                        TextButton(
                            onClick = onSaveAndOpenHistory,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.btn_save))
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.cd_settings),
                        )
                    }
                }
            }
        }
    } else {
        val saveAlpha by animateFloatAsState(
            targetValue = if (canSave) 1f else 0f,
            label = "HeaderSaveAlpha",
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EntryTabSegmentedRow(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                modifier = Modifier.weight(1f),
            )

            if (!isQuickAddLockedMode) {
                TextButton(
                    onClick = onSaveAndOpenHistory,
                    enabled = canSave,
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .alpha(saveAlpha)
                            .then(if (!canSave) Modifier.clearAndSetSemantics {} else Modifier),
                ) {
                    Text(
                        text = stringResource(R.string.btn_save),
                        maxLines = 1,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = stringResource(R.string.cd_settings),
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryTabSegmentedRow(
    selectedTab: TransactionType,
    onSelectTab: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        EntryTabs.forEachIndexed { index, tab ->
            val label =
                when (tab) {
                    TransactionType.EXPENSE -> stringResource(R.string.tab_expense)
                    TransactionType.INCOME -> stringResource(R.string.tab_income)
                    TransactionType.TRANSFER -> stringResource(R.string.tab_transfer)
                    TransactionType.ADJUSTMENT -> ""
                }
            SegmentedButton(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = EntryTabs.size),
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryGridSection(
    categories: List<Category>,
    selectedCategoryId: Long?,
    suggestedCategoryIds: Set<Long>,
    onSelectCategory: (Long?) -> Unit,
    onOpenMore: () -> Unit,
) {
    val gridCategories = categories.take(FIXED_GRID_MAX_CHIPS)
    val selectedOverflow =
        selectedCategoryId?.let { id ->
            if (gridCategories.none { it.id == id }) {
                categories.firstOrNull { it.id == id }
            } else {
                null
            }
        }
    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        gridCategories.forEach { category ->
            CategoryChip(
                category = category,
                isSelected = category.id == selectedCategoryId,
                isSuggested = category.id in suggestedCategoryIds,
                onClick = { onSelectCategory(category.id) },
            )
        }

        if (categories.size > FIXED_GRID_MAX_CHIPS || selectedOverflow != null) {
            if (selectedOverflow != null) {
                val overflowColor = CategoryIcons.colorForIndex(selectedOverflow.colorIndex)
                val overflowCd =
                    stringResource(
                        R.string.cd_category_overflow_selected_format,
                        selectedOverflow.name,
                    )
                Surface(
                    onClick = onOpenMore,
                    shape = RoundedCornerShape(16.dp),
                    color = overflowColor.copy(alpha = 0.20f),
                    border = BorderStroke(1.5.dp, overflowColor),
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .semantics { contentDescription = overflowCd },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(CategoryIcons.drawableFor(selectedOverflow.iconKey)),
                            contentDescription = null,
                            tint = overflowColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = selectedOverflow.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            } else {
                val cdMore = stringResource(R.string.cd_category_more)
                Surface(
                    onClick = onOpenMore,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier =
                        Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = cdMore },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.category_more_chip),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferPocketSelector(
    fromPocketName: String,
    fromPocketKind: PocketKind,
    toPocketName: String,
    toPocketKind: PocketKind,
    isSamePocket: Boolean,
    canSwap: Boolean,
    onPickSource: () -> Unit,
    onPickTarget: () -> Unit,
    onSwap: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                onClick = onPickSource,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(CategoryIcons.drawableForPocket(fromPocketKind)),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = fromPocketName.ifEmpty { stringResource(R.string.pocket_select_source_title) },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onSwap,
                enabled = canSwap,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_swap),
                    contentDescription = stringResource(R.string.cd_swap_pockets),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Surface(
                onClick = onPickTarget,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(CategoryIcons.drawableForPocket(toPocketKind)),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = toPocketName.ifEmpty { stringResource(R.string.transfer_target_missing) },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (isSamePocket) {
            Text(
                text = stringResource(R.string.transfer_same_pocket_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactContextRow(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    showDateChips: Boolean,
    tab: TransactionType,
    selectedPocketName: String,
    selectedPocketKind: PocketKind,
    note: String,
    onToggleDate: () -> Unit,
    onOpenPocket: () -> Unit,
    onOpenNote: () -> Unit,
) {
    val dateLabel =
        FormatHelpers
            .formatRelativeDateUiText(
                epochDay = selectedDate.toEpochDay(),
                todayEpochDay = todayDate.toEpochDay(),
            ).asString()
    val pocketLabel = stringResource(R.string.pocket_prefix_format, selectedPocketName)
    val noteLabel = note.ifBlank { stringResource(R.string.note_placeholder) }
    val dateHighlighted = showDateChips || selectedDate != todayDate
    val noteHighlighted = note.isNotBlank()
    val isLargeFont = LocalDensity.current.fontScale >= 1.35f

    if (isLargeFont) {
        FlowRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ContextPillItem(
                iconRes = R.drawable.ic_calendar,
                iconCd = stringResource(R.string.cd_pick_date),
                label = dateLabel,
                highlighted = dateHighlighted,
                onClick = onToggleDate,
            )
            if (tab != TransactionType.TRANSFER) {
                ContextPillItem(
                    iconRes = CategoryIcons.drawableForPocket(selectedPocketKind),
                    iconCd = stringResource(R.string.cd_pick_pocket),
                    label = pocketLabel,
                    highlighted = false,
                    onClick = onOpenPocket,
                )
            }
            ContextPillItem(
                iconRes = R.drawable.ic_note,
                iconCd = stringResource(R.string.cd_pick_note),
                label = noteLabel,
                highlighted = noteHighlighted,
                onClick = onOpenNote,
            )
        }
    } else {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(onClick = onToggleDate)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_calendar),
                        contentDescription = stringResource(R.string.cd_pick_date),
                        tint =
                            if (dateHighlighted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (dateHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                        color =
                            if (dateHighlighted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .width(1.dp)
                            .height(18.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                )

                if (tab != TransactionType.TRANSFER) {
                    Row(
                        modifier =
                            Modifier
                                .weight(1f, fill = false)
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable(onClick = onOpenPocket)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(CategoryIcons.drawableForPocket(selectedPocketKind)),
                            contentDescription = stringResource(R.string.cd_pick_pocket),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = pocketLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }

                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(onClick = onOpenNote)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_note),
                        contentDescription = stringResource(R.string.cd_pick_note),
                        tint =
                            if (noteHighlighted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = noteLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (noteHighlighted) FontWeight.Medium else FontWeight.Normal,
                        color =
                            when {
                                noteHighlighted -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextPillItem(
    iconRes: Int,
    iconCd: String,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color =
            if (highlighted) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = iconCd,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllCategoriesSheet(
    categories: List<Category>,
    selectedCategoryId: Long?,
    suggestedCategoryIds: Set<Long>,
    onSelectCategory: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.category_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            HorizontalDivider()
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clickable { onSelectCategory(null) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.category_uncategorized),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedCategoryId == null) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = stringResource(R.string.cd_category_selected),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                items(categories, key = { it.id }) { cat ->
                    val isSelected = cat.id == selectedCategoryId
                    val isSuggested = cat.id in suggestedCategoryIds
                    val catColor = CategoryIcons.colorForIndex(cat.colorIndex)
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clickable { onSelectCategory(cat.id) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(CategoryIcons.drawableFor(cat.iconKey)),
                            contentDescription = null,
                            tint = catColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = cat.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSuggested && !isSelected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sparkles),
                                contentDescription = stringResource(R.string.cd_category_suggested),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (isSelected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = stringResource(R.string.cd_category_selected),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(
    initialNote: String,
    recentNotes: List<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var noteDraft by remember(initialNote) { mutableStateOf(initialNote) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.note_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (noteDraft.isNotEmpty()) {
                    TextButton(
                        onClick = { noteDraft = "" },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.note_clear))
                    }
                }
            }

            OutlinedTextField(
                value = noteDraft,
                onValueChange = { next -> noteDraft = next.take(NoteNormalizer.MAX_NOTE_LENGTH) },
                placeholder = { Text(stringResource(R.string.note_input_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(noteDraft) }),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
            )

            if (recentNotes.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.note_suggestions_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(recentNotes, key = { it }) { suggestion ->
                        FilterChip(
                            selected = noteDraft == suggestion,
                            onClick = { noteDraft = suggestion },
                            label = {
                                Text(
                                    text = suggestion,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
            }

            Button(
                onClick = { onConfirm(noteDraft) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(stringResource(R.string.note_done))
            }
        }
    }
}

private val EntryTabs = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)

private const val FIXED_GRID_MAX_CHIPS = 8

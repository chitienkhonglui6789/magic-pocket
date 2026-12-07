package com.magicpocket.app.feature.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import com.magicpocket.app.ui.components.DateChipsRow
import com.magicpocket.app.ui.components.FormatHelpers
import com.magicpocket.app.ui.components.LastSavedDisplay
import com.magicpocket.app.ui.components.LastSavedLine
import com.magicpocket.app.ui.components.PocketIcons
import com.magicpocket.app.ui.components.PocketSheet
import com.magicpocket.app.ui.components.SaveSoundPlayer
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.components.rememberAppHapticPerformer
import com.magicpocket.app.ui.theme.CardShape
import com.magicpocket.app.ui.theme.CtaShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.app.ui.theme.PillShape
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
    onNavigateBack: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val semanticColors = LocalSemanticColors.current
    val haptic = rememberAppHapticPerformer()

    val onEditLastTransaction =
        remember(viewModel) { { txId: Long -> viewModel.onEvent(EntryEvent.EditLastTransaction(txId)) } }
    val onUndoLastTransaction =
        remember(viewModel) { { tx: Transaction -> viewModel.onEvent(EntryEvent.UndoLastTransaction(tx)) } }
    val onCancelEdit = remember(viewModel) { { viewModel.onEvent(EntryEvent.CancelEdit) } }
    val onToggleUnit = remember(viewModel) { { viewModel.onEvent(EntryEvent.ToggleUnit) } }
    val onPickPocket = remember(viewModel) { { viewModel.onEvent(EntryEvent.OpenPocketSheet) } }
    val onToggleDate = remember(viewModel) { { viewModel.onEvent(EntryEvent.ToggleDateChips) } }
    val onOpenNote = remember(viewModel) { { viewModel.onEvent(EntryEvent.OpenNoteSheet) } }
    val onSelectDate =
        remember(viewModel) { { date: LocalDate -> viewModel.onEvent(EntryEvent.SelectDate(date)) } }
    val onRetrySave = remember(viewModel) { { viewModel.onEvent(EntryEvent.RetrySave) } }
    val onKeypadToken =
        remember(viewModel) { { token: KeypadToken -> viewModel.onEvent(EntryEvent.OnKeypadToken(token)) } }
    val onSelectType =
        remember(viewModel) { { type: TransactionType -> viewModel.onEvent(EntryEvent.SelectType(type)) } }
    val onKeypadSaveClick = remember(viewModel) { { viewModel.onEvent(EntryEvent.Save) } }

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

                is EntryEffect.NavigateToEditTransaction -> {
                    onEditTransaction(effect.transactionId)
                }
            }
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(semanticColors.entryBackground),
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
                        .padding(top = 6.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // 1. Top Bar: LastSavedLine + Settings (or Edit header) + optional Locked badge
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EntryHeaderRow(
                        isEditMode = state.isEditMode,
                        isQuickAddLockedMode = state.isQuickAddLockedMode,
                        lastSavedDisplay = state.lastSavedDisplay,
                        onEditLastTransaction = onEditLastTransaction,
                        onUndoLastTransaction = onUndoLastTransaction,
                        onOpenSettings = onOpenSettings,
                        onCancelEdit = onCancelEdit,
                    )

                    if (state.isQuickAddLockedMode) {
                        Surface(
                            shape = PillShape,
                            color = semanticColors.surfaceSecondary,
                            border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                            modifier =
                                Modifier
                                    .padding(horizontal = 16.dp)
                                    .fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_lock),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.entry_locked_mode_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // 2. Generous breathable space + Centered AmountDisplay
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AmountDisplay(
                        rawAmount = state.rawAmount,
                        parseResult = state.parseResult,
                        selectedType = state.selectedType,
                        unit = state.unit,
                        showFirstRunPlaceholder = state.showFirstRunPlaceholder,
                        isQuickAddLockedMode = state.isQuickAddLockedMode,
                        postSaveSubline = state.postSaveSubline,
                        lastSavedDisplay = state.lastSavedDisplay,
                        onToggleUnit = onToggleUnit,
                        onUndoLastTransaction = onUndoLastTransaction,
                        saveSuccessNonce = state.saveSuccessNonce,
                        lastSavedAnimationText = state.lastSavedAnimationText,
                    )
                }

                // 3. Compact 1-line metadata row (Ngày · Túi · Ghi chú) + DateChips + inline error
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val selectedPocket = state.selectedPocket

                    ContextPillsRow(
                        selectedDate = state.selectedDate,
                        todayDate = state.todayDate,
                        showDateChips = state.showDateChips,
                        selectedPocketName = selectedPocket?.pocket?.name.orEmpty(),
                        selectedPocketKind = selectedPocket?.pocket?.kind ?: PocketKind.CASH,
                        note = state.note,
                        onToggleDate = onToggleDate,
                        onOpenPocket = onPickPocket,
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
                            shape = CardShape,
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

        // 4. 4x4 AmountKeypad pinned at bottom
        AmountKeypad(
            selectedType = state.selectedType,
            unit = state.unit,
            saveEnabled = state.canSave,
            isSaving = state.isSaving,
            onToken = onKeypadToken,
            onSelectType = onSelectType,
            onSaveClick = onKeypadSaveClick,
        )
    }

    if (state.showPocketSheet) {
        PocketSheet(
            title = stringResource(R.string.pocket_select_title),
            pockets = state.activePockets,
            selectedPocketId = state.selectedPocketId,
            hideBalances = state.isQuickAddLockedMode,
            showManageAction = !state.isQuickAddLockedMode,
            onSelectPocket = { viewModel.onEvent(EntryEvent.SelectPocket(it)) },
            onManagePockets = onOpenPockets,
            onDismiss = { viewModel.onEvent(EntryEvent.ClosePocketSheet) },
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
    isQuickAddLockedMode: Boolean,
    lastSavedDisplay: LastSavedDisplay,
    onEditLastTransaction: (Long) -> Unit,
    onUndoLastTransaction: (Transaction) -> Unit,
    onOpenSettings: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    if (isEditMode) {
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
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.cd_close),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.entry_edit_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onCancelEdit,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.btn_cancel_edit),
                    color = semanticColors.accentBlue,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    } else {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        end = if (isQuickAddLockedMode) 16.dp else 8.dp,
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LastSavedLine(
                display = lastSavedDisplay,
                onEditLastTransaction = onEditLastTransaction,
                onUndoLastTransaction = onUndoLastTransaction,
                allowEdit = !isQuickAddLockedMode,
                modifier = Modifier.weight(1f),
            )

            if (!isQuickAddLockedMode) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContextPillsRow(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    showDateChips: Boolean,
    selectedPocketName: String,
    selectedPocketKind: PocketKind,
    note: String,
    onToggleDate: () -> Unit,
    onOpenPocket: () -> Unit,
    onOpenNote: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    val dateLabel =
        FormatHelpers
            .formatRelativeDateUiText(
                epochDay = selectedDate.toEpochDay(),
                todayEpochDay = todayDate.toEpochDay(),
            ).asString()
    val dateHighlighted = showDateChips || selectedDate != todayDate
    val noteHighlighted = note.isNotBlank()

    val pickDateCd = stringResource(R.string.cd_pick_date)
    val pickPocketCd = stringResource(R.string.cd_pick_pocket)
    val pickNoteCd = stringResource(R.string.cd_pick_note)

    val pocketLabel =
        if (selectedPocketName.isNotBlank()) {
            stringResource(R.string.pocket_prefix_format, selectedPocketName)
        } else {
            stringResource(R.string.pocket_select_title)
        }

    val strokeWidthPx = with(LocalDensity.current) { 1.dp.toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Date Pill
        Surface(
            onClick = onToggleDate,
            shape = PillShape,
            color = if (dateHighlighted) semanticColors.accentBlueTint else semanticColors.entryBackground,
            border =
                BorderStroke(
                    width = 1.dp,
                    color = if (dateHighlighted) semanticColors.accentBlueBorder else semanticColors.hairlineBorder,
                ),
            modifier =
                Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .semantics { contentDescription = pickDateCd },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_calendar),
                    contentDescription = null,
                    tint =
                        if (dateHighlighted) {
                            semanticColors.accentBlue
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (dateHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                    color =
                        if (dateHighlighted) {
                            semanticColors.accentBlue
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 2. Pocket Pill
        Surface(
            onClick = onOpenPocket,
            shape = PillShape,
            color = semanticColors.entryBackground,
            border = BorderStroke(1.dp, semanticColors.hairlineBorder),
            modifier =
                Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .semantics { contentDescription = pickPocketCd },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(PocketIcons.drawableForPocket(selectedPocketKind)),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = pocketLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 136.dp),
                )
            }
        }

        // 3. Note Pill (dashed 1dp border when empty, solid blue tint + snippet when filled)
        Surface(
            onClick = onOpenNote,
            shape = PillShape,
            color = if (noteHighlighted) semanticColors.accentBlueTint else semanticColors.entryBackground,
            border =
                if (noteHighlighted) {
                    BorderStroke(1.dp, semanticColors.accentBlueBorder)
                } else {
                    null
                },
            modifier =
                Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .then(
                        if (!noteHighlighted) {
                            Modifier.drawBehind {
                                val halfStroke = strokeWidthPx / 2f
                                val cornerRadius = (size.height - strokeWidthPx) / 2f
                                drawRoundRect(
                                    color = semanticColors.dashedBorder,
                                    topLeft = Offset(halfStroke, halfStroke),
                                    size = Size(size.width - strokeWidthPx, size.height - strokeWidthPx),
                                    cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                                    style = Stroke(width = strokeWidthPx, pathEffect = dashEffect),
                                )
                            }
                        } else {
                            Modifier
                        },
                    ).semantics { contentDescription = pickNoteCd },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_note),
                    contentDescription = null,
                    tint =
                        if (noteHighlighted) {
                            semanticColors.accentBlue
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text =
                        if (noteHighlighted) {
                            note.trim()
                        } else {
                            stringResource(R.string.note_add_pill)
                        },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (noteHighlighted) FontWeight.Medium else FontWeight.Normal,
                    color =
                        if (noteHighlighted) {
                            semanticColors.accentBlue
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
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
    val semanticColors = LocalSemanticColors.current
    var noteDraft by remember(initialNote) { mutableStateOf(initialNote) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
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
                        Text(
                            text = stringResource(R.string.note_clear),
                            color = semanticColors.accentBlue,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = noteDraft,
                onValueChange = { next -> noteDraft = next.take(NoteNormalizer.MAX_NOTE_LENGTH) },
                placeholder = { Text(stringResource(R.string.note_input_hint)) },
                singleLine = true,
                shape = CardShape,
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
                            shape = PillShape,
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = semanticColors.accentBlueTint,
                                    selectedLabelColor = semanticColors.accentBlue,
                                ),
                            border =
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = noteDraft == suggestion,
                                    borderColor = semanticColors.hairlineBorder,
                                    selectedBorderColor = semanticColors.accentBlueBorder,
                                ),
                            label = {
                                Text(
                                    text = suggestion,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                        )
                    }
                }
            }

            Button(
                onClick = { onConfirm(noteDraft) },
                shape = CtaShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = semanticColors.ctaContainer,
                        contentColor = semanticColors.ctaContent,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp),
            ) {
                Text(
                    text = stringResource(R.string.note_done),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

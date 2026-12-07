package com.magicpocket.app.feature.pockets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.AppHapticType
import com.magicpocket.app.ui.components.EmptyState
import com.magicpocket.app.ui.components.MoneyText
import com.magicpocket.app.ui.components.PocketIcons
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.components.rememberAppHapticPerformer
import com.magicpocket.app.ui.theme.CardShape
import com.magicpocket.app.ui.theme.KeypadKeyShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.app.ui.theme.PillShape
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.parser.MoneyFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketsScreen(
    viewModel: PocketsViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenPocketDetail: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = rememberAppHapticPerformer()
    val semanticColors = LocalSemanticColors.current

    val adjustedLabel = stringResource(R.string.pocket_adjust_saved)
    val undoLabel = stringResource(R.string.action_undo)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is PocketsEffect.ShowMessage -> {
                    val msg = effect.message.asString(context)
                    launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                is PocketsEffect.ShowAdjustmentUndoSnackbar -> {
                    launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result =
                            snackbarHostState.showSnackbar(
                                message = adjustedLabel,
                                actionLabel = undoLabel,
                                duration = SnackbarDuration.Short,
                            )
                        if (result == SnackbarResult.ActionPerformed) {
                            haptic.perform(AppHapticType.UNDO)
                            viewModel.onEvent(PocketsEvent.UndoAdjustBalance(effect.transaction))
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = semanticColors.listBackground,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_pockets)) },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = semanticColors.listBackground,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                actions = {
                    IconButton(
                        onClick = { viewModel.onEvent(PocketsEvent.OpenAddDialog) },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.pockets_add),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.activePockets.isEmpty() && state.archivedPockets.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.pockets_empty),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
            )
        } else {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "month_selector") {
                    MonthSelectorHeader(
                        year = state.selectedMonth.year,
                        month = state.selectedMonth.monthValue,
                        canGoNext = state.canGoNextMonth,
                        onPrevMonth = { viewModel.onEvent(PocketsEvent.PreviousMonth) },
                        onNextMonth = { viewModel.onEvent(PocketsEvent.NextMonth) },
                    )
                }

                item(key = "total_balance_header") {
                    TotalBalanceHeaderRow(totalBalance = state.totalBalance)
                }

                itemsIndexed(
                    items = state.activePockets,
                    key = { _, item -> "active_pocket_${item.item.pocket.id}" },
                ) { index, item ->
                    val pocketId = item.item.pocket.id
                    val hasTxns = state.hasTransactionsByPocketId[pocketId] ?: true
                    val canArchiveOrDelete = state.activePockets.size > 1
                    ActivePocketCard(
                        listItem = item,
                        canMoveUp = index > 0,
                        canMoveDown = index < state.activePockets.lastIndex,
                        canDelete = !hasTxns && canArchiveOrDelete,
                        canArchive = hasTxns && canArchiveOrDelete,
                        onClick = { onOpenPocketDetail(pocketId) },
                        onAdjustBalance = { viewModel.onEvent(PocketsEvent.OpenAdjustDialog(item.item)) },
                        onEdit = { viewModel.onEvent(PocketsEvent.OpenEditDialog(item.item.pocket)) },
                        onMoveUp = { viewModel.onEvent(PocketsEvent.MovePocketUp(pocketId)) },
                        onMoveDown = { viewModel.onEvent(PocketsEvent.MovePocketDown(pocketId)) },
                        onArchive = { viewModel.onEvent(PocketsEvent.ArchivePocket(pocketId)) },
                        onDelete = { viewModel.onEvent(PocketsEvent.DeletePocket(pocketId)) },
                    )
                }

                if (state.archivedPockets.isNotEmpty()) {
                    item(key = "archived_toggle") {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable(role = Role.Button) {
                                        viewModel.onEvent(PocketsEvent.ToggleArchivedExpanded)
                                    }.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        R.string.pockets_archived_toggle_format,
                                        state.archivedPockets.size,
                                    ),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier =
                                    Modifier
                                        .size(20.dp)
                                        .rotate(if (state.isArchivedExpanded) 90f else 0f),
                            )
                        }
                    }

                    if (state.isArchivedExpanded) {
                        itemsIndexed(
                            items = state.archivedPockets,
                            key = { _, item -> "archived_pocket_${item.pocket.id}" },
                        ) { _, item ->
                            ArchivedPocketCard(
                                item = item,
                                onClick = { onOpenPocketDetail(item.pocket.id) },
                                onUnarchive = { viewModel.onEvent(PocketsEvent.UnarchivePocket(item.pocket)) },
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    if (state.showEditorDialog) {
        PocketEditorDialog(
            editingPocket = state.editingPocket,
            onSave = { name, kind, initialBalance ->
                viewModel.onEvent(PocketsEvent.SavePocket(name, kind, initialBalance))
            },
            onDismiss = { viewModel.onEvent(PocketsEvent.CloseEditorDialog) },
        )
    }

    state.adjustingPocket?.let { target ->
        BalanceAdjustDialog(
            item = target,
            onConfirm = { actualBalance, note ->
                viewModel.onEvent(
                    PocketsEvent.ConfirmAdjustBalance(
                        pocketId = target.pocket.id,
                        actualBalanceVnd = actualBalance,
                        note = note,
                    ),
                )
            },
            onDismiss = { viewModel.onEvent(PocketsEvent.CloseAdjustDialog) },
        )
    }
}

@Composable
internal fun MonthSelectorHeader(
    year: Int,
    month: Int,
    canGoNext: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPrevMonth,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_left),
                contentDescription = stringResource(R.string.cd_prev_month),
            )
        }

        Text(
            text = stringResource(R.string.stats_month_title_format, month, year),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        IconButton(
            onClick = onNextMonth,
            enabled = canGoNext,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.cd_next_month),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TotalBalanceHeaderRow(totalBalance: Money) {
    val semanticColors = LocalSemanticColors.current
    Surface(
        shape = CardShape,
        color = semanticColors.surfaceSecondary,
        border = BorderStroke(1.dp, semanticColors.hairlineBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        FlowRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.pockets_total_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MoneyText(
                money = totalBalance,
                style = MaterialTheme.typography.titleMedium,
                color =
                    if (totalBalance.isNegative) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivePocketCard(
    listItem: PocketListItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDelete: Boolean,
    canArchive: Boolean,
    onClick: () -> Unit,
    onAdjustBalance: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    val item = listItem.item
    val semanticColors = LocalSemanticColors.current
    var menuExpanded by remember { mutableStateOf(false) }
    val adjustLabel = stringResource(R.string.pocket_action_adjust)
    val editLabel = stringResource(R.string.pocket_action_edit)
    val moveUpLabel = stringResource(R.string.cd_pocket_move_up)
    val moveDownLabel = stringResource(R.string.cd_pocket_move_down)
    val deleteLabel = stringResource(R.string.pocket_action_delete)
    val archiveLabel = stringResource(R.string.pocket_action_archive)

    val a11yActions =
        buildList {
            add(
                CustomAccessibilityAction(adjustLabel) {
                    onAdjustBalance()
                    true
                },
            )
            add(
                CustomAccessibilityAction(editLabel) {
                    onEdit()
                    true
                },
            )
            if (canMoveUp) {
                add(
                    CustomAccessibilityAction(moveUpLabel) {
                        onMoveUp()
                        true
                    },
                )
            }
            if (canMoveDown) {
                add(
                    CustomAccessibilityAction(moveDownLabel) {
                        onMoveDown()
                        true
                    },
                )
            }
            if (canDelete) {
                add(
                    CustomAccessibilityAction(deleteLabel) {
                        onDelete()
                        true
                    },
                )
            } else if (canArchive) {
                add(
                    CustomAccessibilityAction(archiveLabel) {
                        onArchive()
                        true
                    },
                )
            }
        }

    Card(
        onClick = onClick,
        shape = CardShape,
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, semanticColors.hairlineBorder),
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics { customActions = a11yActions },
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(PocketIcons.drawableForPocket(item.pocket.kind)),
                        contentDescription = null,
                        tint = semanticColors.accentBlue,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = item.pocket.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(PocketIcons.labelForPocketKind(item.pocket.kind)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                MoneyText(
                    money = item.balance,
                    style = MaterialTheme.typography.titleLarge,
                    color =
                        if (item.balance.isNegative) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.pockets_monthly_summary_format,
                            MoneyFormatter.formatCompact(listItem.monthlyIncome),
                            MoneyFormatter.formatCompact(listItem.monthlyExpense),
                        ),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.cd_more_actions),
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(adjustLabel) },
                            onClick = {
                                menuExpanded = false
                                onAdjustBalance()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(editLabel) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text(moveUpLabel) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveUp()
                                },
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text(moveDownLabel) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveDown()
                                },
                            )
                        }
                        if (canDelete) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = deleteLabel,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        } else if (canArchive) {
                            DropdownMenuItem(
                                text = { Text(archiveLabel) },
                                onClick = {
                                    menuExpanded = false
                                    onArchive()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedPocketCard(
    item: PocketWithBalance,
    onClick: () -> Unit,
    onUnarchive: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    Card(
        onClick = onClick,
        shape = CardShape,
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, semanticColors.hairlineBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.pocket.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MoneyText(
                    money = item.balance,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onUnarchive,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(stringResource(R.string.pocket_action_unarchive))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PocketEditorDialog(
    editingPocket: Pocket?,
    onSave: (name: String, kind: PocketKind, initialBalanceVnd: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    var name by rememberSaveable(editingPocket?.id) { mutableStateOf(editingPocket?.name.orEmpty()) }
    var kindName by rememberSaveable(editingPocket?.id) {
        mutableStateOf((editingPocket?.kind ?: PocketKind.CASH).name)
    }
    val kind = PocketKind.valueOf(kindName)
    var balanceText by rememberSaveable(editingPocket?.id) {
        mutableStateOf(editingPocket?.initialBalance?.amountVnd?.toString() ?: "0")
    }

    val parsedBalance = balanceText.trim().toLongOrNull()
    val validBalance =
        parsedBalance?.takeIf { it in -Money.MAX_AMOUNT.amountVnd..Money.MAX_AMOUNT.amountVnd }
    val validName = name.trim().isNotEmpty() && name.trim().length <= 50

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        title = {
            Text(
                if (editingPocket == null) {
                    stringResource(R.string.pocket_dialog_add_title)
                } else {
                    stringResource(R.string.pocket_dialog_edit_title)
                },
            )
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    label = { Text(stringResource(R.string.pocket_name_label)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.pocket_kind_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PocketKind.entries.forEach { entry ->
                        val isSelected = kind == entry
                        FilterChip(
                            selected = isSelected,
                            onClick = { kindName = entry.name },
                            label = { Text(stringResource(PocketIcons.labelForPocketKind(entry))) },
                            shape = PillShape,
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedContainerColor = semanticColors.accentBlueTint,
                                    selectedLabelColor = semanticColors.accentBlue,
                                ),
                            border =
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = semanticColors.hairlineBorder,
                                    selectedBorderColor = semanticColors.accentBlueBorder,
                                    borderWidth = 1.dp,
                                    selectedBorderWidth = 1.dp,
                                ),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }

                val isNegativeInput = balanceText.trimStart().startsWith("-")
                val toggleSignCd =
                    if (isNegativeInput) {
                        stringResource(R.string.cd_toggle_sign_negative)
                    } else {
                        stringResource(R.string.cd_toggle_sign_positive)
                    }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { raw ->
                            if (raw.isEmpty() || raw == "-" || raw.toLongOrNull() != null) {
                                balanceText = raw
                            }
                        },
                        label = { Text(stringResource(R.string.pocket_initial_balance_label)) },
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                        keyboardActions =
                            KeyboardActions(
                                onDone = {
                                    val balance = validBalance
                                    if (validName && balance != null) {
                                        onSave(name.trim(), kind, balance)
                                    }
                                },
                            ),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { balanceText = toggleNumericSign(balanceText) },
                        shape = KeypadKeyShape,
                        colors =
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = semanticColors.surfaceSecondary,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier =
                            Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .semantics { contentDescription = toggleSignCd },
                    ) {
                        Text(
                            text = "±",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val balance = validBalance ?: return@TextButton
                    onSave(name.trim(), kind, balance)
                },
                enabled = validName && validBalance != null,
            ) {
                Text(stringResource(R.string.pocket_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pocket_cancel))
            }
        },
    )
}

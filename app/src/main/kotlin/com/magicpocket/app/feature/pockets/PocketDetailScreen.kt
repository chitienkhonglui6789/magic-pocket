package com.magicpocket.app.feature.pockets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.magicpocket.app.ui.theme.CtaShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.app.ui.theme.PillShape
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.MoneyFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketDetailScreen(
    viewModel: PocketDetailViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    onRepeatTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = rememberAppHapticPerformer()
    val semanticColors = LocalSemanticColors.current

    val deletedLabel = stringResource(R.string.history_txn_deleted)
    val adjustedLabel = stringResource(R.string.pocket_adjust_saved)
    val undoLabel = stringResource(R.string.action_undo)
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is PocketDetailEffect.NavigateToEdit -> {
                    onEditTransaction(effect.transactionId)
                }

                is PocketDetailEffect.NavigateToRepeat -> {
                    onRepeatTransaction(effect.transactionId)
                }

                PocketDetailEffect.NavigateBack -> {
                    onNavigateBack()
                }

                PocketDetailEffect.ShowDeletedUndoSnackbar -> {
                    launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result =
                            snackbarHostState.showSnackbar(
                                message = deletedLabel,
                                actionLabel = undoLabel,
                                duration = SnackbarDuration.Short,
                            )
                        if (result == SnackbarResult.ActionPerformed) {
                            haptic.perform(AppHapticType.UNDO)
                            viewModel.onEvent(PocketDetailEvent.UndoDelete)
                        }
                    }
                }

                is PocketDetailEffect.ShowAdjustmentUndoSnackbar -> {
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
                            viewModel.onEvent(PocketDetailEvent.UndoAdjustBalance(effect.transaction))
                        }
                    }
                }

                is PocketDetailEffect.ShowMessage -> {
                    val msg = effect.message.asString(context)
                    launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            }
        }
    }

    val pocket = state.pocket

    Scaffold(
        modifier = modifier,
        containerColor = semanticColors.listBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = pocket?.pocket?.name.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = semanticColors.listBackground,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_left),
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    if (pocket != null && !pocket.pocket.isArchived) {
                        TextButton(
                            onClick = { viewModel.onEvent(PocketDetailEvent.OpenAdjustDialog) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.pocket_detail_adjust_short),
                                color = semanticColors.accentBlue,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    if (pocket != null) {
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
                                    text = { Text(stringResource(R.string.pocket_dialog_edit_title)) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.onEvent(PocketDetailEvent.OpenEditDialog)
                                    },
                                )
                                if (pocket.pocket.isArchived) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pocket_action_unarchive)) },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.onEvent(PocketDetailEvent.UnarchivePocket)
                                        },
                                    )
                                } else if (state.canArchive) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pocket_action_archive)) },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.onEvent(PocketDetailEvent.ArchivePocket)
                                        },
                                    )
                                }
                                if (state.canDelete) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.pocket_action_delete),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.onEvent(PocketDetailEvent.DeletePocket)
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            if (pocket != null) {
                PocketSummaryHeaderCard(
                    pocket = pocket,
                    year = state.selectedMonth.year,
                    month = state.selectedMonth.monthValue,
                    canGoNextMonth = state.canGoNextMonth,
                    monthlyIncome = state.monthlyIncome,
                    monthlyExpense = state.monthlyExpense,
                    onPrevMonth = { viewModel.onEvent(PocketDetailEvent.PreviousMonth) },
                    onNextMonth = { viewModel.onEvent(PocketDetailEvent.NextMonth) },
                )
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.onEvent(PocketDetailEvent.SearchQueryChanged(it)) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.history_search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.onEvent(PocketDetailEvent.SearchQueryChanged("")) },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.cd_history_clear_search),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = CardShape,
                colors =
                    OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = semanticColors.hairlineBorder,
                        focusedBorderColor = semanticColors.accentBlue,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            TypeFilterChipsRow(
                selectedType = state.typeFilter,
                onSelectType = { viewModel.onEvent(PocketDetailEvent.SelectTypeFilter(it)) },
            )

            if (state.dayGroups.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    val hasFilter = state.searchQuery.isNotBlank() || state.typeFilter != null
                    EmptyState(
                        title =
                            if (hasFilter) {
                                stringResource(R.string.history_empty_filtered)
                            } else {
                                stringResource(R.string.pocket_detail_empty)
                            },
                    )
                }
            } else {
                val onTapTransaction: (Transaction) -> Unit =
                    remember(viewModel) {
                        { tx -> viewModel.onEvent(PocketDetailEvent.TapTransaction(tx)) }
                    }
                val onRepeatTransaction: (Transaction) -> Unit =
                    remember(viewModel) {
                        { tx -> viewModel.onEvent(PocketDetailEvent.RepeatTransaction(tx)) }
                    }
                val onDeleteTransaction: (Transaction) -> Unit =
                    remember(viewModel) {
                        { tx -> viewModel.onEvent(PocketDetailEvent.DeleteTransaction(tx)) }
                    }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    state.dayGroups.forEach { dayGroup ->
                        item(
                            key = "day_header_${dayGroup.epochDay}",
                            contentType = "day_header",
                        ) {
                            PocketDetailDayHeader(dayGroup = dayGroup)
                        }

                        items(
                            items = dayGroup.transactions,
                            key = { item -> "txn_${item.transaction.id}" },
                            contentType = { "txn" },
                        ) { item ->
                            SwipeableDetailTransactionRow(
                                item = item,
                                onTap = onTapTransaction,
                                onRepeat = onRepeatTransaction,
                                onDelete = onDeleteTransaction,
                            )
                        }
                    }

                    if (state.canLoadMore) {
                        item(
                            key = "load_more",
                            contentType = "load_more",
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.onEvent(PocketDetailEvent.LoadMore) },
                                    shape = CtaShape,
                                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                                    colors =
                                        ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text(stringResource(R.string.history_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showEditorDialog && pocket != null) {
        PocketEditorDialog(
            editingPocket = pocket.pocket,
            onSave = { name, kind, initialBalance ->
                viewModel.onEvent(PocketDetailEvent.SavePocket(name, kind, initialBalance))
            },
            onDismiss = { viewModel.onEvent(PocketDetailEvent.CloseEditDialog) },
        )
    }

    if (state.showAdjustDialog && pocket != null) {
        BalanceAdjustDialog(
            item = pocket,
            onConfirm = { actualBalance, note ->
                viewModel.onEvent(
                    PocketDetailEvent.ConfirmAdjustBalance(
                        actualBalanceVnd = actualBalance,
                        note = note,
                    ),
                )
            },
            onDismiss = { viewModel.onEvent(PocketDetailEvent.CloseAdjustDialog) },
        )
    }
}

@Composable
private fun PocketSummaryHeaderCard(
    pocket: PocketWithBalance,
    year: Int,
    month: Int,
    canGoNextMonth: Boolean,
    monthlyIncome: Money,
    monthlyExpense: Money,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    Card(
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
                .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(PocketIcons.drawableForPocket(pocket.pocket.kind)),
                    contentDescription = null,
                    tint = semanticColors.accentBlue,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text =
                        stringResource(
                            R.string.pocket_detail_balance_format,
                            MoneyFormatter.formatFull(pocket.balance),
                        ),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color =
                        if (pocket.balance.isNegative) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
            }

            MonthSelectorHeader(
                year = year,
                month = month,
                canGoNext = canGoNextMonth,
                onPrevMonth = onPrevMonth,
                onNextMonth = onNextMonth,
            )

            Text(
                text =
                    stringResource(
                        R.string.pockets_monthly_summary_format,
                        MoneyFormatter.formatCompact(monthlyIncome),
                        MoneyFormatter.formatCompact(monthlyExpense),
                    ),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun MonthSelectorHeader(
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

@Composable
private fun TypeFilterChipsRow(
    selectedType: TransactionType?,
    onSelectType: (TransactionType?) -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    val chipColors =
        FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = semanticColors.accentBlueTint,
            selectedLabelColor = semanticColors.accentBlue,
        )

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val options =
            listOf(
                null to R.string.filter_all,
                TransactionType.EXPENSE to R.string.tab_expense,
                TransactionType.INCOME to R.string.tab_income,
            )
        options.forEach { (type, labelRes) ->
            val isSelected = selectedType == type
            FilterChip(
                selected = isSelected,
                onClick = { onSelectType(type) },
                label = { Text(stringResource(labelRes)) },
                shape = PillShape,
                colors = chipColors,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PocketDetailDayHeader(dayGroup: PocketDetailDayGroup) {
    val semanticColors = LocalSemanticColors.current
    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(semanticColors.listBackground)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = dayGroup.dateLabel.asString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        dayGroup.dayNetTotal?.let { net ->
            val prefix =
                when {
                    net.isPositive -> "+"
                    net.isNegative -> "−"
                    else -> ""
                }
            val color =
                when {
                    net.isPositive -> semanticColors.income
                    net.isNegative -> semanticColors.expense
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            MoneyText(
                money = Money(abs(net.amountVnd)),
                compact = true,
                prefix = prefix,
                style = MaterialTheme.typography.bodyMedium,
                color = color,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableDetailTransactionRow(
    item: PocketDetailTransactionItem,
    onTap: (Transaction) -> Unit,
    onRepeat: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState()

    LaunchedEffect(item.transaction.id, dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            delay(350L)
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        onDismiss = { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart) {
                onDelete(item.transaction)
            }
        },
        backgroundContent = {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.cd_delete_txn),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        DetailTransactionRowContent(
            item = item,
            onTap = onTap,
            onRepeat = onRepeat,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun DetailTransactionRowContent(
    item: PocketDetailTransactionItem,
    onTap: (Transaction) -> Unit,
    onRepeat: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    val tx = item.transaction
    val isLargeFont = LocalDensity.current.fontScale >= 1.35f
    val repeatLabel = stringResource(R.string.cd_repeat_txn)
    val deleteLabel = stringResource(R.string.cd_delete_txn)

    val title =
        when (tx.type) {
            TransactionType.ADJUSTMENT -> {
                stringResource(R.string.txn_adjustment_title)
            }

            TransactionType.EXPENSE -> {
                tx.note?.takeIf { it.isNotBlank() } ?: stringResource(R.string.txn_type_expense)
            }

            TransactionType.INCOME -> {
                tx.note?.takeIf { it.isNotBlank() } ?: stringResource(R.string.txn_type_income)
            }
        }

    val amountPrefix =
        when (tx.type) {
            TransactionType.EXPENSE -> "−"
            TransactionType.INCOME -> "+"
            TransactionType.ADJUSTMENT -> if (tx.amount.isPositive) "+" else ""
        }

    val amountColor =
        when (tx.type) {
            TransactionType.INCOME -> semanticColors.income
            TransactionType.EXPENSE -> semanticColors.expense
            TransactionType.ADJUSTMENT -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    val rowMoney =
        if (tx.type == TransactionType.ADJUSTMENT) {
            tx.amount
        } else {
            Money(abs(tx.amount.amountVnd))
        }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = tx.type != TransactionType.ADJUSTMENT) { onTap(tx) }
                .semantics {
                    customActions =
                        buildList {
                            add(
                                CustomAccessibilityAction(deleteLabel) {
                                    onDelete(tx)
                                    true
                                },
                            )
                            if (tx.type != TransactionType.ADJUSTMENT) {
                                add(
                                    CustomAccessibilityAction(repeatLabel) {
                                        onRepeat(tx)
                                        true
                                    },
                                )
                            }
                        }
                },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 60.dp)
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val badgeContainerColor =
                when (tx.type) {
                    TransactionType.INCOME -> semanticColors.incomeTint
                    TransactionType.EXPENSE -> semanticColors.expenseTint
                    TransactionType.ADJUSTMENT -> semanticColors.surfaceSecondary
                }
            val badgeContentColor =
                when (tx.type) {
                    TransactionType.INCOME -> semanticColors.income
                    TransactionType.EXPENSE -> semanticColors.expense
                    TransactionType.ADJUSTMENT -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeContainerColor,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (tx.type == TransactionType.ADJUSTMENT) {
                        Icon(
                            painter = painterResource(R.drawable.ic_adjust),
                            contentDescription = null,
                            tint = badgeContentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = if (tx.type == TransactionType.INCOME) "+" else "−",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = badgeContentColor,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = if (isLargeFont) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isLargeFont) {
                    Spacer(modifier = Modifier.height(2.dp))
                    MoneyText(
                        money = rowMoney,
                        prefix = amountPrefix,
                        style = MaterialTheme.typography.titleMedium,
                        color = amountColor,
                    )
                }
            }

            if (!isLargeFont) {
                Spacer(modifier = Modifier.width(8.dp))
                MoneyText(
                    money = rowMoney,
                    prefix = amountPrefix,
                    style = MaterialTheme.typography.titleMedium,
                    color = amountColor,
                )
            }

            if (tx.type != TransactionType.ADJUSTMENT) {
                IconButton(
                    onClick = { onRepeat(tx) },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_repeat),
                        contentDescription = repeatLabel,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }
        }
    }
    HorizontalDivider(
        thickness = 1.dp,
        color = semanticColors.hairlineBorder,
        modifier = Modifier.padding(start = 68.dp),
    )
}

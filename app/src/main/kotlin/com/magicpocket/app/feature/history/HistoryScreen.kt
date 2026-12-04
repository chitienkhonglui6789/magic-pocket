package com.magicpocket.app.feature.history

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.AppHapticType
import com.magicpocket.app.ui.components.CategoryIcons
import com.magicpocket.app.ui.components.EmptyState
import com.magicpocket.app.ui.components.MoneyText
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.components.rememberAppHapticPerformer
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.MoneyFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    snackbarHostState: SnackbarHostState,
    onEditTransaction: (Long) -> Unit,
    onRepeatTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = rememberAppHapticPerformer()

    val deletedLabel = stringResource(R.string.history_txn_deleted)
    val undoLabel = stringResource(R.string.action_undo)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is HistoryEffect.NavigateToEdit -> {
                    onEditTransaction(effect.transactionId)
                }

                is HistoryEffect.NavigateToRepeat -> {
                    onRepeatTransaction(effect.transactionId)
                }

                HistoryEffect.ShowDeletedUndoSnackbar -> {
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
                            viewModel.onEvent(HistoryEvent.UndoDelete)
                        }
                    }
                }

                is HistoryEffect.ShowMessage -> {
                    val msg = effect.message.asString(context)
                    launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.filter.query,
                onValueChange = { viewModel.onEvent(HistoryEvent.SearchQueryChanged(it)) },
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
                    if (state.filter.query.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.onEvent(HistoryEvent.SearchQueryChanged("")) },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.cd_history_clear_search),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors =
                    OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                modifier = Modifier.weight(1f),
            )

            Surface(
                onClick = { viewModel.onEvent(HistoryEvent.OpenFilterSheet) },
                shape = RoundedCornerShape(16.dp),
                color =
                    if (state.hasAnyFilterActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 52.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_filter),
                        contentDescription = stringResource(R.string.cd_history_filter),
                        tint =
                            if (state.hasAnyFilterActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    )
                }
            }
        }

        if (state.hasAnyFilterActive || state.sortByAmountDesc) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text =
                            if (state.sortByAmountDesc) {
                                stringResource(R.string.history_large_expenses_title)
                            } else {
                                stringResource(R.string.history_active_filter_badge)
                            },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { viewModel.onEvent(HistoryEvent.ResetFilter) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.filter_reset))
                    }
                }
            }
        }

        if (state.uncategorizedCount > 0) {
            Surface(
                onClick = { viewModel.onEvent(HistoryEvent.OpenQuickCategorize) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .defaultMinSize(minHeight = 48.dp),
            ) {
                FlowRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text =
                            stringResource(
                                R.string.history_uncategorized_banner_format,
                                state.uncategorizedCount,
                            ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = stringResource(R.string.history_uncategorized_cta),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (state.dayGroups.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title =
                        if (state.hasAnyFilterActive) {
                            stringResource(R.string.history_empty_filtered)
                        } else {
                            stringResource(R.string.history_empty)
                        },
                    iconRes = R.drawable.ic_nav_history,
                )
            }
        } else {
            val onTapTransaction: (Transaction) -> Unit =
                remember(viewModel) {
                    { tx -> viewModel.onEvent(HistoryEvent.TapTransaction(tx)) }
                }
            val onRepeatTransaction: (Transaction) -> Unit =
                remember(viewModel) {
                    { tx -> viewModel.onEvent(HistoryEvent.RepeatTransaction(tx)) }
                }
            val onDeleteTransaction: (Transaction) -> Unit =
                remember(viewModel) {
                    { tx -> viewModel.onEvent(HistoryEvent.DeleteTransaction(tx)) }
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
                        DayGroupHeader(dayGroup = dayGroup)
                    }

                    items(
                        items = dayGroup.transactions,
                        key = { item -> "txn_${item.transaction.id}" },
                        contentType = { "txn" },
                    ) { item ->
                        SwipeableTransactionRow(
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
                                onClick = { viewModel.onEvent(HistoryEvent.LoadMore) },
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

    if (state.showFilterSheet) {
        HistoryFilterSheet(
            currentFilter = state.filter,
            currentPreset = state.datePreset,
            pockets = state.pockets,
            categories = state.categories,
            resolveRange = viewModel::dateRangeForPreset,
            onApply = { filter, preset ->
                viewModel.onEvent(HistoryEvent.ApplyFilter(filter, preset))
            },
            onReset = { viewModel.onEvent(HistoryEvent.ResetFilter) },
            onDismiss = { viewModel.onEvent(HistoryEvent.CloseFilterSheet) },
        )
    }

    if (state.showQuickCategorizeSheet) {
        QuickCategorizeSheet(
            state = state.quickCategorize,
            onAssignCategory = { viewModel.onEvent(HistoryEvent.AssignQuickCategory(it)) },
            onSkip = { viewModel.onEvent(HistoryEvent.SkipQuickCategorize) },
            onUndo = { viewModel.onEvent(HistoryEvent.UndoQuickCategorize) },
            onConfirmBulk = { viewModel.onEvent(HistoryEvent.ConfirmBulkCategorize) },
            onDismissBulk = { viewModel.onEvent(HistoryEvent.DismissBulkCategorize) },
            onDismiss = { viewModel.onEvent(HistoryEvent.CloseQuickCategorize) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayGroupHeader(dayGroup: HistoryDayGroup) {
    val semanticColors = LocalSemanticColors.current
    val dayExpenseCd =
        if (dayGroup.dayExpenseTotal.isPositive) {
            stringResource(
                R.string.cd_history_day_expense_format,
                MoneyFormatter.formatVietnameseWords(dayGroup.dayExpenseTotal),
            )
        } else {
            ""
        }
    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = dayGroup.dateLabel.asString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        when {
            dayGroup.dayExpenseTotal.isPositive -> {
                Text(
                    text =
                        stringResource(
                            R.string.history_day_expense_format,
                            MoneyFormatter.formatCompact(dayGroup.dayExpenseTotal),
                        ),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = dayExpenseCd },
                )
            }

            dayGroup.hasNoSpendMark && dayGroup.transactions.isEmpty() -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_no_spend),
                        contentDescription = null,
                        tint = semanticColors.noSpend,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.history_day_no_spend),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = semanticColors.noSpend,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTransactionRow(
    item: HistoryTransactionItem,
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
        TransactionRowContent(
            item = item,
            onTap = onTap,
            onRepeat = onRepeat,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun TransactionRowContent(
    item: HistoryTransactionItem,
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
            TransactionType.TRANSFER -> {
                stringResource(
                    R.string.txn_transfer_title_format,
                    item.pocketName,
                    item.toPocketName.orEmpty(),
                )
            }

            TransactionType.ADJUSTMENT -> {
                stringResource(R.string.txn_adjustment_title)
            }

            TransactionType.EXPENSE, TransactionType.INCOME -> {
                item.category?.name ?: stringResource(R.string.category_uncategorized)
            }
        }

    val amountPrefix =
        when (tx.type) {
            TransactionType.EXPENSE -> "−"
            TransactionType.INCOME -> "+"
            TransactionType.TRANSFER -> ""
            TransactionType.ADJUSTMENT -> if (tx.amount.isPositive) "+" else ""
        }

    val amountColor =
        when (tx.type) {
            TransactionType.INCOME -> semanticColors.income
            TransactionType.EXPENSE -> MaterialTheme.colorScheme.onSurface
            TransactionType.TRANSFER -> semanticColors.transfer
            TransactionType.ADJUSTMENT -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    val iconRes =
        when (tx.type) {
            TransactionType.TRANSFER -> {
                R.drawable.ic_swap
            }

            TransactionType.ADJUSTMENT -> {
                R.drawable.ic_adjust
            }

            TransactionType.EXPENSE, TransactionType.INCOME -> {
                item.category?.let { CategoryIcons.drawableFor(it.iconKey) } ?: R.drawable.ic_cat_more
            }
        }

    val iconTint =
        when (tx.type) {
            TransactionType.TRANSFER -> {
                semanticColors.transfer
            }

            TransactionType.ADJUSTMENT -> {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            TransactionType.EXPENSE, TransactionType.INCOME -> {
                item.category?.let { CategoryIcons.colorForIndex(it.colorIndex) }
                    ?: MaterialTheme.colorScheme.onSurfaceVariant
            }
        }

    val rowMoney =
        if (tx.type == TransactionType.ADJUSTMENT) {
            tx.amount
        } else {
            Money(kotlin.math.abs(tx.amount.amountVnd))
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
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = iconTint.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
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
                if (item.subtitle.isNotEmpty()) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(start = 68.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HistoryFilterSheet(
    currentFilter: TransactionFilter,
    currentPreset: DateRangePreset,
    pockets: List<PocketWithBalance>,
    categories: List<Category>,
    resolveRange: (DateRangePreset) -> Pair<Long?, Long?>,
    onApply: (TransactionFilter, DateRangePreset) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedType by remember(currentFilter) { mutableStateOf(currentFilter.type) }
    var selectedPocketId by remember(currentFilter) { mutableStateOf(currentFilter.pocketId) }
    var selectedCategoryId by remember(currentFilter) { mutableStateOf(currentFilter.categoryId) }
    var uncategorizedOnly by remember(currentFilter) { mutableStateOf(currentFilter.uncategorizedOnly) }
    var selectedPreset by remember(currentPreset) { mutableStateOf(currentPreset) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )

            Text(
                text = stringResource(R.string.filter_type_label),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedType == null,
                    onClick = { selectedType = null },
                    label = { Text(stringResource(R.string.filter_all)) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
                listOf(
                    TransactionType.EXPENSE to R.string.txn_type_expense,
                    TransactionType.INCOME to R.string.txn_type_income,
                    TransactionType.TRANSFER to R.string.txn_type_transfer,
                    TransactionType.ADJUSTMENT to R.string.txn_type_adjustment,
                ).forEach { (type, resId) ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = if (selectedType == type) null else type },
                        label = { Text(stringResource(resId)) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.filter_uncategorized_only),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                )
                Switch(
                    checked = uncategorizedOnly,
                    onCheckedChange = { checked ->
                        uncategorizedOnly = checked
                        if (checked) selectedCategoryId = null
                    },
                )
            }

            Text(
                text = stringResource(R.string.filter_pocket_label),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedPocketId == null,
                    onClick = { selectedPocketId = null },
                    label = { Text(stringResource(R.string.filter_all)) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
                pockets.forEach { item ->
                    FilterChip(
                        selected = selectedPocketId == item.pocket.id,
                        onClick = {
                            selectedPocketId =
                                if (selectedPocketId == item.pocket.id) null else item.pocket.id
                        },
                        label = { Text(item.pocket.name) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                }
            }

            if (!uncategorizedOnly) {
                Text(
                    text = stringResource(R.string.filter_category_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedCategoryId == null,
                        onClick = { selectedCategoryId = null },
                        label = { Text(stringResource(R.string.filter_all)) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                selectedCategoryId =
                                    if (selectedCategoryId == cat.id) null else cat.id
                            },
                            label = { Text(cat.name) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.filter_date_range_label),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    DateRangePreset.ALL to R.string.filter_date_all,
                    DateRangePreset.THIS_MONTH to R.string.filter_date_this_month,
                    DateRangePreset.LAST_MONTH to R.string.filter_date_last_month,
                    DateRangePreset.LAST_7_DAYS to R.string.filter_date_7_days,
                    DateRangePreset.LAST_30_DAYS to R.string.filter_date_30_days,
                ).forEach { (preset, labelRes) ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { selectedPreset = preset },
                        label = { Text(stringResource(labelRes)) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onReset,
                    modifier =
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.filter_reset))
                }
                Button(
                    onClick = {
                        val (start, end) =
                            if (selectedPreset == DateRangePreset.CUSTOM) {
                                currentFilter.startMillis to currentFilter.endMillis
                            } else {
                                resolveRange(selectedPreset)
                            }
                        onApply(
                            TransactionFilter(
                                query = currentFilter.query,
                                pocketId = selectedPocketId,
                                categoryId = if (uncategorizedOnly) null else selectedCategoryId,
                                uncategorizedOnly = uncategorizedOnly,
                                type = selectedType,
                                startMillis = start,
                                endMillis = end,
                            ),
                            selectedPreset,
                        )
                    },
                    modifier =
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.filter_apply))
                }
            }
        }
    }
}

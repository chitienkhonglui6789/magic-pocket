package com.magicpocket.app.feature.stats

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.CategoryIcons
import com.magicpocket.app.ui.components.EmptyState
import com.magicpocket.app.ui.components.MoneyText
import com.magicpocket.app.ui.components.MonthlyBudgetDialog
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.components.hasNotificationPermission
import com.magicpocket.app.ui.components.openNotificationSettings
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.BudgetStatus
import com.magicpocket.domain.model.CategorySpend
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.parser.MoneyFormatter
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    snackbarHostState: SnackbarHostState,
    openRecapInitially: Boolean,
    onOpenCategoryHistory: (categoryId: Long?, uncategorizedOnly: Boolean, startMillis: Long, endMillis: Long) -> Unit,
    onOpenMonthHistory: (startMillis: Long, endMillis: Long) -> Unit,
    onAddForDate: (epochDay: Long) -> Unit,
    onNavigateToQuickCategorize: () -> Unit,
    onNavigateToPockets: () -> Unit,
    onNavigateToBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showNotifRationaleDialog by rememberSaveable { mutableStateOf(false) }
    val deniedMessage = stringResource(R.string.settings_notif_permission_denied)
    val openSettingsLabel = stringResource(R.string.settings_open_system_settings)

    val notifPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                coroutineScope.launch {
                    val result =
                        snackbarHostState.showSnackbar(
                            message = deniedMessage,
                            actionLabel = openSettingsLabel,
                            duration = SnackbarDuration.Long,
                        )
                    if (result == SnackbarResult.ActionPerformed) {
                        openNotificationSettings(context)
                    }
                }
            }
        }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is StatsEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message.asString(context))
                }
            }
        }
    }

    LaunchedEffect(openRecapInitially, state.weeklyRecap != null) {
        if (openRecapInitially && state.weeklyRecap != null) {
            viewModel.onEvent(StatsEvent.MarkRecapOpened)
            listState.animateScrollToItem(index = 1)
        }
    }

    val zoneId = viewModel.clock.zoneId()
    val (monthStart, monthEnd) =
        remember(state.selectedMonth, zoneId) {
            TimeBounds.monthRangeMillis(state.selectedMonth, zoneId)
        }
    val currentCanGoNext by rememberUpdatedState(state.canGoNextMonth)
    val swipeThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }

    Column(modifier = modifier.fillMaxSize()) {
        if (state.isLoading) {
            LinearProgressIndicator(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp),
            )
        }

        LazyColumn(
            state = listState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        var accumulatedDragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { accumulatedDragX = 0f },
                            onDragCancel = { accumulatedDragX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                accumulatedDragX += dragAmount
                            },
                            onDragEnd = {
                                if (accumulatedDragX > swipeThresholdPx) {
                                    viewModel.onEvent(StatsEvent.PrevMonth)
                                } else if (accumulatedDragX < -swipeThresholdPx && currentCanGoNext) {
                                    viewModel.onEvent(StatsEvent.NextMonth)
                                }
                                accumulatedDragX = 0f
                            },
                        )
                    },
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "month_header") {
                MonthSelectorHeader(
                    year = state.selectedMonth.year,
                    month = state.selectedMonth.monthValue,
                    canGoNext = state.canGoNextMonth,
                    onPrevMonth = { viewModel.onEvent(StatsEvent.PrevMonth) },
                    onNextMonth = { viewModel.onEvent(StatsEvent.NextMonth) },
                )
            }

            if (state.weeklyRecap != null) {
                item(key = "weekly_recap") {
                    WeekRecapCard(
                        recap = state.weeklyRecap!!,
                        expanded = state.isRecapExpanded,
                        onToggleExpanded = { viewModel.onEvent(StatsEvent.ToggleRecapExpanded) },
                        onActionCategorize = onNavigateToQuickCategorize,
                        onActionReconcile = onNavigateToPockets,
                        onActionBackup = onNavigateToBackup,
                    )
                }
            }

            if (state.showWidgetTip) {
                item(key = "widget_tip") {
                    WidgetTipCard(
                        onDismiss = { viewModel.onEvent(StatsEvent.DismissWidgetTip) },
                    )
                }
            }

            val stats = state.monthlyStats
            if (stats != null) {
                item(key = "summary_cards") {
                    SummaryMetricsCard(
                        totalExpense = stats.totalExpense,
                        totalIncome = stats.totalIncome,
                        net = stats.net,
                        expenseChangePercent = stats.expenseChangePercent,
                    )
                }

                item(key = "budget_card") {
                    MonthlyBudgetCard(
                        budgetStatus = stats.budgetStatus,
                        onOpenEditBudget = { viewModel.onEvent(StatsEvent.OpenBudgetDialog) },
                        onViewLargeExpenses = { onOpenMonthHistory(monthStart, monthEnd) },
                    )
                }

                item(key = "category_breakdown") {
                    CategoryBreakdownCard(
                        breakdown = stats.categoryBreakdown,
                        onSelectCategory = { item ->
                            onOpenCategoryHistory(
                                item.category?.id,
                                item.category == null,
                                monthStart,
                                monthEnd,
                            )
                        },
                    )
                }
            }

            if (state.insights.isNotEmpty()) {
                item(key = "insights_card") {
                    InsightsCard(insights = state.insights)
                }
            }

            item(key = "day_dot_calendar") {
                DayDotCalendar(
                    yearMonth = state.selectedMonth,
                    recordedEpochDays = state.recordedEpochDays,
                    todayEpochDay = state.todayEpochDay,
                    onTapEmptyDay = onAddForDate,
                    onTapRecordedDay = { epochDay ->
                        val (dayStart, dayEnd) = TimeBounds.dayRangeMillis(epochDay, zoneId)
                        onOpenMonthHistory(dayStart, dayEnd)
                    },
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (state.showBudgetDialog) {
        MonthlyBudgetDialog(
            currentBudget = state.monthlyStats?.budgetStatus?.budget,
            onSave = { vnd ->
                viewModel.onEvent(StatsEvent.SaveBudget(vnd))
                if (
                    vnd != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !hasNotificationPermission(context)
                ) {
                    showNotifRationaleDialog = true
                }
            },
            onDismiss = { viewModel.onEvent(StatsEvent.CloseBudgetDialog) },
        )
    }

    if (showNotifRationaleDialog && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AlertDialog(
            onDismissRequest = { showNotifRationaleDialog = false },
            title = { Text(stringResource(R.string.settings_notif_permission_rationale_title)) },
            text = { Text(stringResource(R.string.stats_budget_notif_rationale_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotifRationaleDialog = false
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                ) {
                    Text(stringResource(R.string.settings_notif_permission_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotifRationaleDialog = false }) {
                    Text(stringResource(R.string.pocket_cancel))
                }
            },
        )
    }
}

@Composable
private fun MonthSelectorHeader(
    year: Int,
    month: Int,
    canGoNext: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
            style = MaterialTheme.typography.titleLarge,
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
private fun SummaryMetricsCard(
    totalExpense: Money,
    totalIncome: Money,
    net: Money,
    expenseChangePercent: Int?,
) {
    val semanticColors = LocalSemanticColors.current
    val largeFont = LocalConfiguration.current.fontScale >= 1.35f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (largeFont) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text(
                            text = stringResource(R.string.stats_expense_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MoneyText(
                            money = totalExpense,
                            style = MaterialTheme.typography.titleLarge,
                            color = semanticColors.expense,
                        )
                        expenseChangePercent?.let { pct ->
                            val momText =
                                when {
                                    pct > 0 -> stringResource(R.string.stats_mom_increase_format, pct)
                                    pct < 0 -> stringResource(R.string.stats_mom_decrease_format, pct)
                                    else -> stringResource(R.string.stats_mom_same)
                                }
                            Text(
                                text = momText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Column {
                        Text(
                            text = stringResource(R.string.stats_income_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MoneyText(
                            money = totalIncome,
                            style = MaterialTheme.typography.titleLarge,
                            color = semanticColors.income,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.stats_expense_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MoneyText(
                            money = totalExpense,
                            style = MaterialTheme.typography.titleLarge,
                            color = semanticColors.expense,
                        )
                        expenseChangePercent?.let { pct ->
                            val momText =
                                when {
                                    pct > 0 -> stringResource(R.string.stats_mom_increase_format, pct)
                                    pct < 0 -> stringResource(R.string.stats_mom_decrease_format, pct)
                                    else -> stringResource(R.string.stats_mom_same)
                                }
                            Text(
                                text = momText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = stringResource(R.string.stats_income_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MoneyText(
                            money = totalIncome,
                            style = MaterialTheme.typography.titleLarge,
                            color = semanticColors.income,
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.stats_net_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MoneyText(
                    money = net,
                    style = MaterialTheme.typography.titleMedium,
                    color =
                        if (net.isNegative) {
                            semanticColors.warningNeutral
                        } else {
                            semanticColors.income
                        },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyBudgetCard(
    budgetStatus: BudgetStatus?,
    onOpenEditBudget: () -> Unit,
    onViewLargeExpenses: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.stats_budget_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = onOpenEditBudget,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        if (budgetStatus == null) {
                            stringResource(R.string.stats_budget_set_cta)
                        } else {
                            stringResource(R.string.stats_budget_edit_cta)
                        },
                    )
                }
            }

            if (budgetStatus == null) {
                Text(
                    text = stringResource(R.string.stats_budget_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val progress = (budgetStatus.percentUsed / 100f).coerceIn(0f, 1f)
                val barColor =
                    if (budgetStatus.percentUsed >= 80) {
                        semanticColors.warningNeutral
                    } else {
                        MaterialTheme.colorScheme.primary
                    }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )

                Text(
                    text =
                        stringResource(
                            R.string.stats_budget_used_format,
                            MoneyFormatter.formatCompact(budgetStatus.spent),
                            MoneyFormatter.formatCompact(budgetStatus.budget),
                            budgetStatus.percentUsed,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val overspent = budgetStatus.overspentAmount
                if (overspent != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text =
                                stringResource(
                                    R.string.stats_budget_overspent_format,
                                    MoneyFormatter.formatCompact(overspent),
                                ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = semanticColors.warningNeutral,
                            fontWeight = FontWeight.Medium,
                        )
                        TextButton(
                            onClick = onViewLargeExpenses,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.stats_budget_overspent_action))
                        }
                    }
                } else {
                    val daily = budgetStatus.dailyAllowance
                    val statusText =
                        if (daily != null) {
                            stringResource(
                                R.string.stats_budget_remaining_daily_format,
                                MoneyFormatter.formatCompact(budgetStatus.remaining),
                                MoneyFormatter.formatCompact(daily),
                            )
                        } else {
                            stringResource(
                                R.string.stats_budget_remaining_only_format,
                                MoneyFormatter.formatCompact(budgetStatus.remaining),
                            )
                        }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    breakdown: List<CategorySpend>,
    onSelectCategory: (CategorySpend) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.stats_breakdown_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            if (breakdown.isEmpty()) {
                EmptyState(title = stringResource(R.string.stats_breakdown_empty))
            } else {
                val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                val uncategorizedTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                breakdown.forEach { item ->
                    val cat = item.category
                    val label =
                        cat?.name
                            ?: stringResource(R.string.category_uncategorized)
                    val barColor =
                        if (cat != null) {
                            CategoryIcons.colorForIndex(cat.colorIndex)
                        } else {
                            uncategorizedTint
                        }
                    val pct = (item.shareFraction * 100f).roundToInt()
                    val speechCd =
                        stringResource(
                            R.string.cd_stats_category_bar_format,
                            label,
                            MoneyFormatter.formatVietnameseWords(item.total),
                            pct,
                            item.count,
                        )

                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) { onSelectCategory(item) }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = speechCd
                                },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clearAndSetSemantics {},
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        CategoryIcons.drawableFor(item.category?.iconKey ?: "more"),
                                    ),
                                contentDescription = null,
                                tint = barColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(R.string.stats_category_count_format, item.count),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            MoneyText(
                                money = item.total,
                                compact = true,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeightForMoney = true,
                            )
                        }

                        Canvas(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                        ) {
                            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            drawRoundRect(
                                color = trackColor,
                                size = size,
                                cornerRadius = corner,
                            )
                            val fillWidth = (size.width * item.shareFraction.coerceIn(0.02f, 1f))
                            drawRoundRect(
                                color = barColor,
                                size = Size(width = fillWidth, height = size.height),
                                cornerRadius = corner,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoneyText(
    money: Money,
    compact: Boolean,
    style: androidx.compose.ui.text.TextStyle,
    fontWeightForMoney: Boolean,
) {
    com.magicpocket.app.ui.components.MoneyText(
        money = money,
        compact = compact,
        style = if (fontWeightForMoney) style.copy(fontWeight = FontWeight.SemiBold) else style,
    )
}

@Composable
private fun InsightsCard(insights: List<com.magicpocket.domain.model.Insight>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sparkles),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.stats_insights_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            insights.forEach { insight ->
                Text(
                    text = formatInsightText(insight),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun WidgetTipCard(onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.stats_widget_tip_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.cd_dismiss_tip),
                )
            }
        }
    }
}

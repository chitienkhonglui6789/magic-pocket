package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.EvaluateInsights
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.WeeklyAction
import com.magicpocket.domain.model.WeeklyRecap
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.flow.first
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

class GetWeeklyRecap(
    private val transactionRepository: TransactionRepository,
    private val dayMarkRepository: DayMarkRepository,
    private val categoryRepository: CategoryRepository,
    private val pocketRepository: PocketRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(
        referenceDate: LocalDate? = null,
        preloadedInsightTransactions: List<Transaction>? = null,
        preloadedEarliestDataMillis: Long? = null,
        preloadedUncategorizedCount: Int? = null,
    ): WeeklyRecap {
        val zoneId = clock.zoneId()
        val nowMillis = clock.nowMillis()
        val today = referenceDate ?: TimeBounds.todayDate(clock)
        val (weekStartEpochDay, weekEndEpochDay) = TimeBounds.weekRangeEpochDays(today)

        val (weekStartMillis, weekEndMillis) =
            TimeBounds.weekRangeMillis(
                weekStartEpochDay = weekStartEpochDay,
                weekEndEpochDay = weekEndEpochDay,
                zoneId = zoneId,
            )
        val (prevWeekStartMillis, prevWeekEndMillis) =
            TimeBounds.weekRangeMillis(
                weekStartEpochDay = weekStartEpochDay - 7L,
                weekEndEpochDay = weekEndEpochDay - 7L,
                zoneId = zoneId,
            )

        val weekTransactions =
            if (referenceDate == null && preloadedInsightTransactions != null) {
                preloadedInsightTransactions.filter { it.occurredAtMillis in weekStartMillis until weekEndMillis }
            } else {
                transactionRepository.getPeriodTransactions(weekStartMillis, weekEndMillis)
            }
        val weekExpense =
            Money(
                weekTransactions
                    .filter { it.type == TransactionType.EXPENSE }
                    .sumOf { it.amount.amountVnd },
            )
        val previousWeekExpense = transactionRepository.getPeriodTotals(prevWeekStartMillis, prevWeekEndMillis).expense

        val changePercent =
            if (previousWeekExpense.isPositive) {
                val diff = BigDecimal(weekExpense.amountVnd - previousWeekExpense.amountVnd)
                diff
                    .multiply(BigDecimal(100L))
                    .divide(BigDecimal(previousWeekExpense.amountVnd), 0, RoundingMode.HALF_UP)
                    .toInt()
            } else {
                null
            }

        val txnEpochDays =
            weekTransactions
                .map { TimeBounds.epochDayOf(it.occurredAtMillis, zoneId) }
                .toSet()
        val markEpochDays =
            dayMarkRepository
                .observeByRange(weekStartEpochDay, weekEndEpochDay)
                .first()
                .map { it.dateEpochDay }
                .toSet()
        val recordedDaysCount =
            (txnEpochDays + markEpochDays)
                .count { it in weekStartEpochDay..weekEndEpochDay }

        val uncategorizedCount =
            preloadedUncategorizedCount ?: transactionRepository.observeUncategorizedCount().first()
        val prefs = preferencesRepository.getSnapshot()

        val earliestDataMillis =
            preloadedEarliestDataMillis ?: transactionRepository.getEarliestOccurredAtMillis()
        val insightWindowStart = nowMillis - INSIGHT_LOOKBACK_DAYS * MILLIS_PER_DAY
        val insightTransactions =
            preloadedInsightTransactions
                ?: transactionRepository.getPeriodTransactions(
                    startMillis = minOf(insightWindowStart, weekStartMillis),
                    endMillis = nowMillis + MILLIS_PER_DAY,
                )
        val categoriesById = categoryRepository.observeAll().first().associateBy { it.id }
        val topInsight =
            EvaluateInsights
                .evaluate(
                    allTransactions = insightTransactions,
                    categoriesById = categoriesById,
                    earliestDataMillis = earliestDataMillis,
                    insightsShown = prefs.insightsShown,
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    totalUncategorizedCount = uncategorizedCount,
                ).firstOrNull()

        val recommendedAction =
            resolveRecommendedAction(
                uncategorizedCount = uncategorizedCount,
                weekTransactions = weekTransactions,
                lastBackupAtMillis = prefs.lastBackupAtMillis,
                installedAtMillis = prefs.installedAtMillis,
                earliestDataMillis = earliestDataMillis,
                nowMillis = nowMillis,
            )

        return WeeklyRecap(
            weekStartEpochDay = weekStartEpochDay,
            weekEndEpochDay = weekEndEpochDay,
            weekExpense = weekExpense,
            previousWeekExpense = previousWeekExpense,
            changePercent = changePercent,
            recordedDaysCount = recordedDaysCount,
            uncategorizedCount = uncategorizedCount,
            topInsight = topInsight,
            recommendedAction = recommendedAction,
        )
    }

    private suspend fun resolveRecommendedAction(
        uncategorizedCount: Int,
        weekTransactions: List<Transaction>,
        lastBackupAtMillis: Long?,
        installedAtMillis: Long,
        earliestDataMillis: Long?,
        nowMillis: Long,
    ): WeeklyAction? {
        if (uncategorizedCount >= MIN_UNCATEGORIZED_FOR_ACTION) {
            return WeeklyAction.Categorize(uncategorizedCount)
        }

        val activePockets = pocketRepository.observeActiveWithBalances().first().map { it.pocket }
        val cashPocketIds = activePockets.filter { it.kind == PocketKind.CASH }.map { it.id }.toSet()

        val largeCashExpense =
            weekTransactions.firstOrNull { tx ->
                tx.type == TransactionType.EXPENSE &&
                    tx.pocketId in cashPocketIds &&
                    tx.amount.amountVnd >= LARGE_CASH_EXPENSE_VND
            }
        val lastAdjustmentMillis = transactionRepository.getLastAdjustmentMillis()
        val needsPeriodicReconcile =
            lastAdjustmentMillis == null ||
                (nowMillis - lastAdjustmentMillis) >= RECONCILE_INTERVAL_DAYS * MILLIS_PER_DAY

        if (largeCashExpense != null) {
            val pocket = activePockets.firstOrNull { it.id == largeCashExpense.pocketId }
            if (pocket != null) {
                return WeeklyAction.ReconcileBalance(pocket.id, pocket.name)
            }
        } else if (needsPeriodicReconcile && activePockets.isNotEmpty()) {
            val targetPocket = activePockets.firstOrNull { it.kind == PocketKind.CASH } ?: activePockets.first()
            return WeeklyAction.ReconcileBalance(targetPocket.id, targetPocket.name)
        }

        val referenceMillis = lastBackupAtMillis ?: installedAtMillis.takeIf { it > 0L } ?: earliestDataMillis
        val daysSinceLastBackup =
            if (referenceMillis == null) {
                0
            } else {
                ((nowMillis - referenceMillis) / MILLIS_PER_DAY).coerceAtLeast(0L).toInt()
            }
        val newTxnCount =
            if (lastBackupAtMillis == null) {
                transactionRepository.countAll()
            } else {
                transactionRepository.countSince(lastBackupAtMillis)
            }

        if (daysSinceLastBackup > BACKUP_REMINDER_DAYS && newTxnCount >= BACKUP_MIN_NEW_TXNS) {
            return WeeklyAction.BackupData(
                daysSinceLastBackup = daysSinceLastBackup,
                newTransactionCount = newTxnCount,
            )
        }

        return null
    }

    companion object {
        private const val MIN_UNCATEGORIZED_FOR_ACTION = 3
        private const val LARGE_CASH_EXPENSE_VND = 500_000L
        private const val RECONCILE_INTERVAL_DAYS = 30L
        private const val BACKUP_REMINDER_DAYS = 30
        private const val BACKUP_MIN_NEW_TXNS = 50
        private const val INSIGHT_LOOKBACK_DAYS = 90L
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}

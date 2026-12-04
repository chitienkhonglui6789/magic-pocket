package com.magicpocket.domain.logic

import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.NoteNormalizer
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.ln

class CategorySuggester(
    private val minTotalTransactions: Int = DEFAULT_MIN_TOTAL_TRANSACTIONS,
    private val weightFrequency: Double = DEFAULT_WEIGHT_FREQUENCY,
    private val weightAmount: Double = DEFAULT_WEIGHT_AMOUNT,
    private val weightTimeBucket: Double = DEFAULT_WEIGHT_TIME_BUCKET,
    private val weightNote: Double = DEFAULT_WEIGHT_NOTE,
    private val scoreThreshold: Double = DEFAULT_SCORE_THRESHOLD,
    private val marginThreshold: Double = DEFAULT_MARGIN_THRESHOLD,
    private val maxSuggestions: Int = DEFAULT_MAX_SUGGESTIONS,
) {
    private enum class TimeBucket {
        MORNING,
        NOON,
        AFTERNOON,
        EVENING,
        NIGHT,
    }

    private data class ScoredCategory(
        val categoryId: Long,
        val sortOrder: Int,
        val score: Double,
    )

    fun suggest(
        transactionType: TransactionType,
        visibleCategories: List<Category>,
        allTransactionsCount: Int,
        historicalTransactions: List<Transaction>,
        amount: Money?,
        note: String,
        nowMillis: Long,
        zoneId: ZoneId,
    ): List<Long> {
        if (allTransactionsCount < minTotalTransactions) return emptyList()
        val expectedKind =
            when (transactionType) {
                TransactionType.EXPENSE -> CategoryKind.EXPENSE
                TransactionType.INCOME -> CategoryKind.INCOME
                TransactionType.TRANSFER, TransactionType.ADJUSTMENT -> return emptyList()
            }

        val candidates = visibleCategories.filter { !it.isHidden && it.kind == expectedKind }
        if (candidates.isEmpty()) return emptyList()

        val lookbackStartMillis = nowMillis - LOOKBACK_DAYS * MILLIS_PER_DAY
        val matchingTypeTxns = historicalTransactions.filter { it.type == transactionType && it.categoryId != null }
        val byCategory = matchingTypeTxns.groupBy { it.categoryId!! }

        val counts30d =
            candidates.associate { cat ->
                val count = byCategory[cat.id].orEmpty().count { it.occurredAtMillis >= lookbackStartMillis }
                cat.id to count
            }
        val maxCount30d = counts30d.values.maxOrNull() ?: 0
        val currentBucket = timeBucketOf(nowMillis, zoneId)
        val inputTokens = NoteNormalizer.tokenize(note).toSet()
        val targetAmount = amount?.takeIf { it.isPositive }?.amountVnd

        val scored =
            candidates
                .map { cat ->
                    val catTxns = byCategory[cat.id].orEmpty()
                    val freqScore =
                        if (maxCount30d > 0) {
                            ln(1.0 + (counts30d[cat.id] ?: 0)) / ln(1.0 + maxCount30d)
                        } else {
                            0.0
                        }

                    val amountScore =
                        if (targetAmount != null && catTxns.isNotEmpty()) {
                            val closeCount =
                                catTxns.count { tx ->
                                    abs(tx.amount.amountVnd - targetAmount) * 20L <= targetAmount
                                }
                            closeCount.toDouble() / catTxns.size.toDouble()
                        } else {
                            0.0
                        }

                    val timeScore =
                        if (catTxns.isNotEmpty()) {
                            val sameBucketCount =
                                catTxns.count { tx ->
                                    timeBucketOf(tx.occurredAtMillis, zoneId) == currentBucket
                                }
                            sameBucketCount.toDouble() / catTxns.size.toDouble()
                        } else {
                            0.0
                        }

                    val noteScore =
                        if (inputTokens.isNotEmpty() && catTxns.isNotEmpty()) {
                            val historicalTokens =
                                catTxns
                                    .flatMap { tx -> NoteNormalizer.tokenize(tx.note) }
                                    .toSet()
                            if (historicalTokens.isEmpty()) {
                                0.0
                            } else {
                                inputTokens.count { it in historicalTokens }.toDouble() / inputTokens.size.toDouble()
                            }
                        } else {
                            0.0
                        }

                    val totalScore =
                        weightFrequency * freqScore +
                            weightAmount * amountScore +
                            weightTimeBucket * timeScore +
                            weightNote * noteScore

                    ScoredCategory(
                        categoryId = cat.id,
                        sortOrder = cat.sortOrder,
                        score = totalScore,
                    )
                }.sortedWith(
                    compareByDescending<ScoredCategory> { it.score }
                        .thenBy { it.sortOrder },
                )

        val thirdScore = scored.getOrNull(2)?.score ?: 0.0
        return scored
            .take(maxSuggestions)
            .filter { it.score >= scoreThreshold && (it.score - thirdScore) >= marginThreshold }
            .map { it.categoryId }
    }

    private fun timeBucketOf(
        epochMillis: Long,
        zoneId: ZoneId,
    ): TimeBucket {
        val hour = Instant.ofEpochMilli(epochMillis).atZone(zoneId).hour
        return when (hour) {
            in 5..10 -> TimeBucket.MORNING
            in 11..13 -> TimeBucket.NOON
            in 14..17 -> TimeBucket.AFTERNOON
            in 18..22 -> TimeBucket.EVENING
            else -> TimeBucket.NIGHT
        }
    }

    companion object {
        const val DEFAULT_MIN_TOTAL_TRANSACTIONS = 20
        const val DEFAULT_WEIGHT_FREQUENCY = 0.30
        const val DEFAULT_WEIGHT_AMOUNT = 0.30
        const val DEFAULT_WEIGHT_TIME_BUCKET = 0.20
        const val DEFAULT_WEIGHT_NOTE = 0.20
        const val DEFAULT_SCORE_THRESHOLD = 0.35
        const val DEFAULT_MARGIN_THRESHOLD = 0.05
        const val DEFAULT_MAX_SUGGESTIONS = 2
        private const val LOOKBACK_DAYS = 30L
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}

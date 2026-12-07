package com.magicpocket.data.repository

import androidx.sqlite.db.SimpleSQLiteQuery
import com.magicpocket.data.db.dao.PocketTypeTotalRow
import com.magicpocket.data.db.dao.TransactionDao
import com.magicpocket.data.db.dao.TypeTotalRow
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.data.mapper.toDomain
import com.magicpocket.data.mapper.toEntity
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketMonthlySummary
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.AmountParser
import com.magicpocket.domain.repository.PeriodTotals
import com.magicpocket.domain.repository.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

class TransactionRepositoryImpl(
    private val transactionDao: TransactionDao,
    private val logger: AppLogger? = null,
) : TransactionRepository {
    override fun observeByPeriod(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>> =
        transactionDao.observeByPeriod(startMillis, endMillis).map { list -> list.map { it.toDomain() } }

    override fun observeByPocketAndPeriod(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>> =
        transactionDao
            .observeByPocketAndPeriod(pocketId, startMillis, endMillis)
            .map { list -> list.map { it.toDomain() } }

    override fun observePocketMonthlySummaries(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<PocketMonthlySummary>> =
        transactionDao.observePocketTotals(startMillis, endMillis).map(::mapPocketMonthlySummaries)

    override fun observePocketMonthlySummary(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<PocketMonthlySummary> =
        transactionDao.observePocketTotalsById(pocketId, startMillis, endMillis).map { rows ->
            var income = 0L
            var expense = 0L
            for (row in rows) {
                when (row.type) {
                    TransactionType.INCOME.name -> income = row.total
                    TransactionType.EXPENSE.name -> expense = row.total
                }
            }
            PocketMonthlySummary(
                pocketId = pocketId,
                incomeTotal = Money(income),
                expenseTotal = Money(expense),
            )
        }

    override fun observePocketAllTimeSummaries(): Flow<List<PocketMonthlySummary>> =
        transactionDao.observePocketAllTimeTotals().map(::mapPocketMonthlySummaries)

    override fun observeFiltered(
        filter: TransactionFilter,
        limit: Int,
        offset: Int,
    ): Flow<List<Transaction>> {
        val safeLimit = limit.coerceAtLeast(1)
        val safeOffset = offset.coerceAtLeast(0)
        val sqlQuery = buildFilterQuery(filter = filter, limit = safeLimit, offset = safeOffset)
        return transactionDao.observeFiltered(sqlQuery).map { list -> list.map { it.toDomain() } }
    }

    override fun observeRecent(limit: Int): Flow<List<Transaction>> =
        transactionDao.observeRecent(limit.coerceAtLeast(1)).map { list -> list.map { it.toDomain() } }

    override fun observeLatest(): Flow<Transaction?> = transactionDao.observeLatest().map { it?.toDomain() }

    override suspend fun getById(id: Long): Transaction? = transactionDao.getById(id)?.toDomain()

    override suspend fun insert(
        transaction: Transaction,
        preserveId: Boolean,
    ): AppResult<Transaction> =
        try {
            val entity = transaction.toEntity(preserveId = preserveId)
            val generatedId = transactionDao.insert(entity)
            val finalId = if (preserveId && transaction.id != 0L) transaction.id else generatedId
            AppResult.Success(transaction.copy(id = finalId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "TXN_INSERT_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun update(transaction: Transaction): AppResult<Transaction> =
        try {
            val updatedRows = transactionDao.update(transaction.toEntity(preserveId = true))
            if (updatedRows == 0) {
                AppResult.Failure(AppError.NotFound("Transaction"))
            } else {
                AppResult.Success(transaction)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "TXN_UPDATE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun deleteById(id: Long): AppResult<Unit> =
        try {
            val deletedRows = transactionDao.deleteById(id)
            if (deletedRows == 0) {
                AppResult.Failure(AppError.NotFound("Transaction"))
            } else {
                AppResult.Success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "TXN_DELETE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun countAll(): Int = transactionDao.countAll()

    override suspend fun countSince(millis: Long): Int = transactionDao.countSince(millis)

    override suspend fun getAllNotes(limit: Int): List<String> = transactionDao.getAllNotes(limit.coerceAtLeast(1))

    override suspend fun getLastAdjustmentMillis(): Long? = transactionDao.getLastAdjustmentMillis()

    override suspend fun getEarliestOccurredAtMillis(): Long? = transactionDao.getEarliestOccurredAtMillis()

    override suspend fun getPeriodTransactions(
        startMillis: Long,
        endMillis: Long,
    ): List<Transaction> = transactionDao.getPeriodTransactions(startMillis, endMillis).map { it.toDomain() }

    override suspend fun getPeriodTotals(
        startMillis: Long,
        endMillis: Long,
    ): PeriodTotals = mapPeriodTotals(transactionDao.getPeriodTotals(startMillis, endMillis))

    override fun observeTotals(
        startMillis: Long,
        endMillis: Long,
    ): Flow<PeriodTotals> = transactionDao.observeTotals(startMillis, endMillis).map(::mapPeriodTotals)

    private fun mapPeriodTotals(rows: List<TypeTotalRow>): PeriodTotals {
        var expense = 0L
        var income = 0L
        for (row in rows) {
            when (row.type) {
                TransactionType.EXPENSE.name -> expense = row.total
                TransactionType.INCOME.name -> income = row.total
            }
        }
        return PeriodTotals(
            expense = Money(expense),
            income = Money(income),
        )
    }

    private fun mapPocketMonthlySummaries(rows: List<PocketTypeTotalRow>): List<PocketMonthlySummary> {
        val byPocket = LinkedHashMap<Long, Pair<Long, Long>>()
        for (row in rows) {
            val (income, expense) = byPocket[row.pocketId] ?: (0L to 0L)
            byPocket[row.pocketId] =
                when (row.type) {
                    TransactionType.INCOME.name -> row.total to expense
                    TransactionType.EXPENSE.name -> income to row.total
                    else -> income to expense
                }
        }
        return byPocket.map { (pocketId, totals) ->
            PocketMonthlySummary(
                pocketId = pocketId,
                incomeTotal = Money(totals.first),
                expenseTotal = Money(totals.second),
            )
        }
    }

    private fun buildFilterQuery(
        filter: TransactionFilter,
        limit: Int,
        offset: Int,
    ): SimpleSQLiteQuery {
        val whereClauses = mutableListOf<String>()
        val args = mutableListOf<Any>()

        filter.pocketId?.let { pocketId ->
            whereClauses += "pocketId = ?"
            args += pocketId
        }

        filter.type?.let { type ->
            whereClauses += "type = ?"
            args += type.name
        }

        filter.startMillis?.let { start ->
            whereClauses += "occurredAt >= ?"
            args += start
        }

        filter.endMillis?.let { end ->
            whereClauses += "occurredAt < ?"
            args += end
        }

        val trimmedQuery = filter.query.trim()
        if (trimmedQuery.isNotEmpty()) {
            val escaped = escapeLikePattern(trimmedQuery)
            val textSubClauses = mutableListOf<String>()
            textSubClauses += "note LIKE ? ESCAPE '\\'"
            args += "%$escaped%"

            val cleanedAmount =
                trimmedQuery
                    .lowercase(Locale.ROOT)
                    .replace(".", "")
                    .replace(",", "")
                    .replace(" ", "")
                    .replace("₫", "")
                    .replace("đ", "")
            if (cleanedAmount.isNotEmpty() && cleanedAmount.all { it.isDigit() }) {
                textSubClauses += "CAST(ABS(amount) AS TEXT) LIKE ? ESCAPE '\\'"
                args += "%${escapeLikePattern(cleanedAmount)}%"
                val asLong = cleanedAmount.toLongOrNull()
                if (asLong != null && asLong in 1L..999_999L) {
                    textSubClauses += "ABS(amount) = ?"
                    args += asLong * 1_000L
                }
            } else {
                val normalizedShortcut =
                    trimmedQuery
                        .lowercase(Locale.ROOT)
                        .replace(",", ".")
                        .replace(" ", "")
                if (normalizedShortcut.endsWith("k")) {
                    val numberPart = normalizedShortcut.removeSuffix("k")
                    val parsed = AmountParser.parse(numberPart, AmountUnit.K)
                    if (parsed is AmountParseResult.Valid) {
                        textSubClauses += "ABS(amount) = ?"
                        args += parsed.amount.amountVnd
                    }
                } else if (normalizedShortcut.endsWith("tr")) {
                    val parsed = AmountParser.parse(normalizedShortcut, AmountUnit.K)
                    if (parsed is AmountParseResult.Valid) {
                        textSubClauses += "ABS(amount) = ?"
                        args += parsed.amount.amountVnd
                    }
                }
            }

            whereClauses += "(${textSubClauses.joinToString(" OR ")})"
        }

        val whereSql =
            if (whereClauses.isEmpty()) {
                ""
            } else {
                " WHERE ${whereClauses.joinToString(" AND ")}"
            }

        val sql =
            "SELECT * FROM txn$whereSql ORDER BY occurredAt DESC, createdAt DESC, id DESC LIMIT ? OFFSET ?"
        args += limit
        args += offset
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    private fun escapeLikePattern(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    companion object {
        private const val TAG = "TransactionRepository"
    }
}

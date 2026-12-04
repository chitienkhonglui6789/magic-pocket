package com.magicpocket.data.backup

import com.magicpocket.data.db.dao.CategoryDao
import com.magicpocket.data.db.dao.PocketDao
import com.magicpocket.data.db.dao.TransactionDao
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.BackupError
import com.magicpocket.domain.time.AppClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant
import java.time.format.DateTimeFormatter

class CsvExporter(
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val pocketDao: PocketDao,
    private val clock: AppClock,
    private val logger: AppLogger? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun exportToString(
        startMillis: Long,
        endMillis: Long,
    ): String =
        withContext(ioDispatcher) {
            val zoneId = clock.zoneId()
            val transactions =
                transactionDao
                    .getPeriodTransactions(startMillis, endMillis)
                    .sortedWith(compareBy({ it.occurredAt }, { it.id }))
            val categoriesById = categoryDao.getAllOnce().associateBy { it.id }
            val pocketsById = pocketDao.getAllOnce().associateBy { it.id }

            buildString {
                append(UTF8_BOM)
                append(CSV_HEADER)
                append(CRLF)
                for (tx in transactions) {
                    val zonedDateTime = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId)
                    val dateStr = DATE_FORMATTER.format(zonedDateTime)
                    val timeStr = TIME_FORMATTER.format(zonedDateTime)
                    val categoryName = tx.categoryId?.let { categoriesById[it]?.name }.orEmpty()
                    val pocketName = pocketsById[tx.pocketId]?.name.orEmpty()
                    val toPocketName = tx.toPocketId?.let { pocketsById[it]?.name }.orEmpty()
                    val note = tx.note.orEmpty()

                    append(formatCsvField(dateStr))
                    append(',')
                    append(formatCsvField(timeStr))
                    append(',')
                    append(formatCsvField(tx.type))
                    append(',')
                    append(tx.amount.toString())
                    append(',')
                    append(formatSafeTextField(categoryName))
                    append(',')
                    append(formatSafeTextField(pocketName))
                    append(',')
                    append(formatSafeTextField(toPocketName))
                    append(',')
                    append(formatSafeTextField(note))
                    append(CRLF)
                }
            }
        }

    suspend fun exportToStream(
        startMillis: Long,
        endMillis: Long,
        outputStream: OutputStream,
    ): AppResult<Unit> =
        withContext(ioDispatcher) {
            try {
                val csv = exportToString(startMillis = startMillis, endMillis = endMillis)
                outputStream.write(csv.toByteArray(Charsets.UTF_8))
                outputStream.flush()
                AppResult.Success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.e(TAG, "CSV_EXPORT_IO_FAILED", e)
                AppResult.Failure(AppError.Backup(BackupError.IO_ERROR))
            }
        }

    companion object {
        private const val TAG = "CsvExporter"
        const val UTF8_BOM = "\uFEFF"
        const val CRLF = "\r\n"
        const val CSV_HEADER = "date,time,type,amount_vnd,category,pocket,to_pocket,note"

        private val DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
        private val FORMULA_PREFIXES = charArrayOf('=', '+', '-', '@', '\t', '\r')

        fun neutralizeFormula(value: String): String {
            if (value.isEmpty()) return ""
            return if (value[0] in FORMULA_PREFIXES) {
                "'$value"
            } else {
                value
            }
        }

        fun formatCsvField(value: String): String {
            val needsQuoting =
                value.any { ch ->
                    ch == ',' || ch == '"' || ch == '\r' || ch == '\n'
                }
            return if (needsQuoting) {
                val escaped = value.replace("\"", "\"\"")
                "\"$escaped\""
            } else {
                value
            }
        }

        fun formatSafeTextField(value: String): String = formatCsvField(neutralizeFormula(value))
    }
}

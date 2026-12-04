package com.magicpocket.domain.parser

import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.TransactionType
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate

sealed interface DeeplinkDestination {
    data class Add(
        val prefill: AddPrefillSpec,
    ) : DeeplinkDestination

    data object Overview : DeeplinkDestination

    data object Recap : DeeplinkDestination

    data object Categorize : DeeplinkDestination
}

data class AddPrefillSpec(
    val type: TransactionType = TransactionType.EXPENSE,
    val amount: Money? = null,
    val categoryId: Long? = null,
    val pocketId: Long? = null,
    val toPocketId: Long? = null,
    val date: LocalDate,
    val note: String? = null,
)

object DeeplinkSpecParser {
    const val DEEPLINK_SCHEME = "magicpocket"

    fun parse(
        rawUri: String,
        today: LocalDate,
        validPocketIds: Set<Long>,
        validExpenseCategoryIds: Set<Long>,
        validIncomeCategoryIds: Set<Long>,
    ): DeeplinkDestination? {
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals(DEEPLINK_SCHEME, ignoreCase = true)) return null

        return when (uri.host?.lowercase()) {
            "overview" -> {
                DeeplinkDestination.Overview
            }

            "recap" -> {
                DeeplinkDestination.Recap
            }

            "categorize" -> {
                DeeplinkDestination.Categorize
            }

            "add" -> {
                DeeplinkDestination.Add(
                    parseAddQuery(
                        rawQuery = uri.rawQuery,
                        today = today,
                        validPocketIds = validPocketIds,
                        validExpenseCategoryIds = validExpenseCategoryIds,
                        validIncomeCategoryIds = validIncomeCategoryIds,
                    ),
                )
            }

            else -> {
                null
            }
        }
    }

    private fun parseAddQuery(
        rawQuery: String?,
        today: LocalDate,
        validPocketIds: Set<Long>,
        validExpenseCategoryIds: Set<Long>,
        validIncomeCategoryIds: Set<Long>,
    ): AddPrefillSpec {
        val params = parseQueryParams(rawQuery)

        val type =
            when (params["type"]?.lowercase()) {
                "income" -> TransactionType.INCOME
                "transfer" -> TransactionType.TRANSFER
                else -> TransactionType.EXPENSE
            }

        val amount =
            params["amount"]
                ?.toLongOrNull()
                ?.takeIf { it in 1L..Money.MAX_AMOUNT.amountVnd }
                ?.let(::Money)

        val pocketId =
            params["pocket"]
                ?.toLongOrNull()
                ?.takeIf { it in validPocketIds }

        val toPocketId =
            if (type == TransactionType.TRANSFER) {
                params["to"]
                    ?.toLongOrNull()
                    ?.takeIf { it in validPocketIds && it != pocketId }
            } else {
                null
            }

        val categoryId =
            when (type) {
                TransactionType.EXPENSE -> params["category"]?.toLongOrNull()?.takeIf { it in validExpenseCategoryIds }
                TransactionType.INCOME -> params["category"]?.toLongOrNull()?.takeIf { it in validIncomeCategoryIds }
                TransactionType.TRANSFER, TransactionType.ADJUSTMENT -> null
            }

        val maxAllowedDate = today.plusDays(1)
        val date =
            params["date"]?.let { rawDate ->
                runCatching { LocalDate.parse(rawDate) }
                    .getOrNull()
                    ?.takeIf { !it.isAfter(maxAllowedDate) }
            } ?: today

        val note = params["note"]?.trim()?.take(NoteNormalizer.MAX_NOTE_LENGTH)?.ifEmpty { null }

        return AddPrefillSpec(
            type = type,
            amount = amount,
            categoryId = categoryId,
            pocketId = pocketId,
            toPocketId = toPocketId,
            date = date,
            note = note,
        )
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eqIndex = pair.indexOf('=')
            val rawKey = if (eqIndex >= 0) pair.substring(0, eqIndex) else pair
            val rawVal = if (eqIndex >= 0) pair.substring(eqIndex + 1) else ""
            val key = decodeUtf8(rawKey)
            val value = decodeUtf8(rawVal)
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun decodeUtf8(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8) }.getOrDefault(value)
}

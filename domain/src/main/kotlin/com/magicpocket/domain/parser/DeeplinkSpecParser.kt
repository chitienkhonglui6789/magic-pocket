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

    data object Pockets : DeeplinkDestination
}

data class AddPrefillSpec(
    val type: TransactionType? = null,
    val amount: Money? = null,
    val pocketId: Long? = null,
    val date: LocalDate,
    val note: String? = null,
)

object DeeplinkSpecParser {
    const val DEEPLINK_SCHEME = "magicpocket"

    fun parse(
        rawUri: String,
        today: LocalDate,
        validPocketIds: Set<Long>,
    ): DeeplinkDestination? {
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals(DEEPLINK_SCHEME, ignoreCase = true)) return null

        return when (uri.host?.lowercase()) {
            "pockets" -> {
                DeeplinkDestination.Pockets
            }

            "add" -> {
                DeeplinkDestination.Add(
                    parseAddQuery(
                        rawQuery = uri.rawQuery,
                        today = today,
                        validPocketIds = validPocketIds,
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
    ): AddPrefillSpec {
        val params = parseQueryParams(rawQuery)

        val rawType = params["type"]?.trim()
        val type =
            when {
                rawType.isNullOrEmpty() -> null
                rawType.equals("income", ignoreCase = true) -> TransactionType.INCOME
                rawType.equals("expense", ignoreCase = true) -> TransactionType.EXPENSE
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
            pocketId = pocketId,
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

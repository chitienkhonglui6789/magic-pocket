package com.magicpocket.data.logging

import android.util.Log
import com.magicpocket.data.BuildConfig
import com.magicpocket.domain.repository.AppErrorLogRepository

class AppLogger(
    private val errorLogRepository: AppErrorLogRepository? = null,
) {
    fun d(
        tag: String,
        message: String,
    ) {
        if (BuildConfig.DEBUG) {
            Log.d(redact(tag), redact(message))
        }
    }

    fun i(
        tag: String,
        message: String,
    ) {
        if (BuildConfig.DEBUG) {
            Log.i(redact(tag), redact(message))
        }
    }

    fun w(
        tag: String,
        message: String,
        throwable: Throwable? = null,
    ) {
        if (BuildConfig.DEBUG) {
            val sanitized = redact(message)
            val suffix = throwable?.let { " (${it.javaClass.simpleName})" }.orEmpty()
            Log.w(redact(tag), "$sanitized$suffix")
        }
    }

    suspend fun e(
        tag: String,
        errorCode: String,
        throwable: Throwable? = null,
    ) {
        val safeTag = redact(tag)
        val safeCode = redact(errorCode)
        val exceptionName = throwable?.javaClass?.simpleName?.takeIf { it.isNotBlank() } ?: "Error"

        if (BuildConfig.DEBUG) {
            Log.e(safeTag, "code=$safeCode exception=$exceptionName")
        }

        errorLogRepository?.recordError(
            tag = safeTag,
            errorCode = safeCode,
            exceptionName = exceptionName,
        )
    }

    companion object {
        private val SENSITIVE_KV_REGEX =
            Regex(
                "(?i)\\b(amount|amountVnd|note|pocket|pocketName|toPocket|category|" +
                    "categoryName|name|balance|pin)\\s*[:=]\\s*(?:\"[^\"]*\"|'[^']*'|" +
                    "\\S.*?(?=(?:\\s*[,;\\}\\]\\r\\n]|\\s+[a-zA-Z_][a-zA-Z0-9_]*\\s*[:=]|$)))",
            )
        private val QUOTED_REGEX = Regex(""""[^"]*"|'[^']*'""")
        private val CURRENCY_OR_NUMBER_REGEX =
            Regex("""(?i)(?<!\w)[+-]?\d[\d.,]*(?:\s*(?:k|tr|đ|₫|vnd))?(?!\w)""")
        private val ANY_DIGITS_REGEX = Regex("""\d+""")

        fun redact(raw: String): String {
            if (raw.isEmpty()) return ""
            var sanitized =
                SENSITIVE_KV_REGEX.replace(raw) { match ->
                    val key = match.groupValues[1]
                    "$key=[REDACTED]"
                }
            sanitized = QUOTED_REGEX.replace(sanitized, "[REDACTED]")
            sanitized = CURRENCY_OR_NUMBER_REGEX.replace(sanitized, "[REDACTED]")
            sanitized = ANY_DIGITS_REGEX.replace(sanitized, "[REDACTED]")
            return sanitized.take(MAX_LOG_FIELD_LENGTH)
        }

        private const val MAX_LOG_FIELD_LENGTH = 120
    }
}

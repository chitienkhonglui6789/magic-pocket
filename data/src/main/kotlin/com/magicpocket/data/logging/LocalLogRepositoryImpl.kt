package com.magicpocket.data.logging

import com.magicpocket.domain.model.AppErrorLogEntry
import com.magicpocket.domain.repository.AppErrorLogRepository
import com.magicpocket.domain.time.AppClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
private data class ErrorLogEntryDto(
    val id: String,
    val timestampMillis: Long,
    val tag: String,
    val errorCode: String,
    val exceptionName: String,
) {
    fun toDomain(): AppErrorLogEntry =
        AppErrorLogEntry(
            id = id,
            timestampMillis = timestampMillis,
            tag = tag,
            errorCode = errorCode,
            exceptionName = exceptionName,
        )

    companion object {
        fun fromDomain(entry: AppErrorLogEntry): ErrorLogEntryDto =
            ErrorLogEntryDto(
                id = entry.id,
                timestampMillis = entry.timestampMillis,
                tag = entry.tag,
                errorCode = entry.errorCode,
                exceptionName = entry.exceptionName,
            )
    }
}

class LocalLogRepositoryImpl(
    filesDir: File,
    private val clock: AppClock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppErrorLogRepository {
    private val logFile = File(filesDir, FILE_NAME)
    private val mutex = Mutex()
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    private val logsState = MutableStateFlow<List<AppErrorLogEntry>>(emptyList())

    @Volatile
    private var initialized = false

    override fun observeLogs(): Flow<List<AppErrorLogEntry>> =
        flow {
            ensureLoaded()
            emitAll(logsState)
        }

    private suspend fun ensureLoaded() {
        if (initialized) return
        withContext(ioDispatcher) {
            mutex.withLock {
                if (!initialized) {
                    logsState.value = readFromDiskSync()
                    initialized = true
                }
            }
        }
    }

    override suspend fun recordError(
        tag: String,
        errorCode: String,
        exceptionName: String,
    ) {
        val entry =
            AppErrorLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = clock.nowMillis(),
                tag = AppLogger.redact(tag),
                errorCode = AppLogger.redact(errorCode),
                exceptionName = AppLogger.redact(exceptionName),
            )

        withContext(ioDispatcher) {
            mutex.withLock {
                val current = readFromDiskSync().toMutableList()
                current.add(entry)
                val trimmed =
                    if (current.size > MAX_ENTRIES) {
                        current.takeLast(MAX_ENTRIES)
                    } else {
                        current
                    }
                writeToDiskSync(trimmed)
                logsState.value = trimmed
                initialized = true
            }
        }
    }

    override suspend fun clear() {
        withContext(ioDispatcher) {
            mutex.withLock {
                if (logFile.exists()) {
                    logFile.delete()
                }
                logsState.value = emptyList()
                initialized = true
            }
        }
    }

    private fun readFromDiskSync(): List<AppErrorLogEntry> {
        if (!logFile.exists()) return emptyList()
        return runCatching {
            val content = logFile.readText(Charsets.UTF_8)
            if (content.isBlank()) {
                emptyList()
            } else {
                json
                    .decodeFromString<List<ErrorLogEntryDto>>(content)
                    .takeLast(MAX_ENTRIES)
                    .map { it.toDomain() }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeToDiskSync(entries: List<AppErrorLogEntry>) {
        runCatching {
            logFile.parentFile?.mkdirs()
            val encoded = json.encodeToString(entries.map { ErrorLogEntryDto.fromDomain(it) })
            logFile.writeText(encoded, Charsets.UTF_8)
        }
    }

    companion object {
        const val FILE_NAME = "error_logs.json"
        const val MAX_ENTRIES = 50
    }
}

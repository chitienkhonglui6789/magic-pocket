package com.magicpocket.data.backup

import com.magicpocket.domain.time.AppClock
import java.io.File

class SafetyBackupStore(
    filesDir: File,
    private val clock: AppClock,
    private val retentionDays: Long = DEFAULT_RETENTION_DAYS,
) {
    private val safetyDir = File(filesDir, DIRECTORY_NAME)

    fun writePreRestoreBackup(jsonContent: String): File {
        if (!safetyDir.exists()) {
            safetyDir.mkdirs()
        }
        val now = clock.nowMillis()
        pruneOldBackups(now)
        val target = File(safetyDir, "$FILE_PREFIX$now$FILE_SUFFIX")
        target.writeText(jsonContent, Charsets.UTF_8)
        return target
    }

    fun listBackups(): List<File> {
        if (!safetyDir.exists()) return emptyList()
        return safetyDir
            .listFiles { file ->
                file.isFile && file.name.startsWith(FILE_PREFIX) && file.name.endsWith(FILE_SUFFIX)
            }?.sortedByDescending { extractTimestamp(it) }
            .orEmpty()
    }

    fun pruneOldBackups(nowMillis: Long = clock.nowMillis()) {
        if (!safetyDir.exists()) return
        val maxAgeMillis = retentionDays * MILLIS_PER_DAY
        safetyDir
            .listFiles { file ->
                file.isFile && file.name.startsWith(FILE_PREFIX) && file.name.endsWith(FILE_SUFFIX)
            }?.forEach { file ->
                val ts = extractTimestamp(file)
                if (nowMillis - ts > maxAgeMillis) {
                    file.delete()
                }
            }
    }

    private fun extractTimestamp(file: File): Long {
        val raw =
            file.name
                .removePrefix(FILE_PREFIX)
                .removeSuffix(FILE_SUFFIX)
        return raw.toLongOrNull() ?: file.lastModified()
    }

    companion object {
        const val DIRECTORY_NAME = "safety-backups"
        const val FILE_PREFIX = "pre-restore-"
        const val FILE_SUFFIX = ".json"
        const val DEFAULT_RETENTION_DAYS = 7L
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}

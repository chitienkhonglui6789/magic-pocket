package com.magicpocket.data.backup

import androidx.room.withTransaction
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.dao.CategoryDao
import com.magicpocket.data.db.dao.DayMarkDao
import com.magicpocket.data.db.dao.PocketDao
import com.magicpocket.data.db.dao.TransactionDao
import com.magicpocket.data.db.entity.CategoryEntity
import com.magicpocket.data.db.entity.DayMarkEntity
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.BackupError
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.DayMarkKind
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.time.AppClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.io.InputStream
import java.io.OutputStream

class BackupManager(
    private val database: MagicPocketDatabase,
    private val pocketDao: PocketDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val dayMarkDao: DayMarkDao,
    private val preferencesRepository: PreferencesRepository,
    private val safetyBackupStore: SafetyBackupStore,
    private val clock: AppClock,
    private val appVersion: String,
    private val logger: AppLogger? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    @OptIn(ExperimentalSerializationApi::class)
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = true
        }

    suspend fun createBackupJson(): AppResult<String> =
        withContext(ioDispatcher) {
            try {
                val pockets =
                    pocketDao.getAllOnce().map { entity ->
                        BackupPocketDto(
                            id = entity.id,
                            name = entity.name,
                            kind = entity.kind,
                            initialBalance = entity.initialBalance,
                            sortOrder = entity.sortOrder,
                            isArchived = entity.isArchived,
                            createdAt = entity.createdAt,
                        )
                    }
                val categories =
                    categoryDao.getAllOnce().map { entity ->
                        BackupCategoryDto(
                            id = entity.id,
                            name = entity.name,
                            iconKey = entity.iconKey,
                            colorIndex = entity.colorIndex,
                            kind = entity.kind,
                            sortOrder = entity.sortOrder,
                            isHidden = entity.isHidden,
                            createdAt = entity.createdAt,
                        )
                    }
                val transactions =
                    transactionDao.getAllOnce().map { entity ->
                        BackupTransactionDto(
                            id = entity.id,
                            type = entity.type,
                            amount = entity.amount,
                            categoryId = entity.categoryId,
                            pocketId = entity.pocketId,
                            toPocketId = entity.toPocketId,
                            note = entity.note,
                            occurredAt = entity.occurredAt,
                            createdAt = entity.createdAt,
                            updatedAt = entity.updatedAt,
                        )
                    }
                val dayMarks =
                    dayMarkDao.getAllOnce().map { entity ->
                        BackupDayMarkDto(
                            dateEpochDay = entity.dateEpochDay,
                            kind = entity.kind,
                            createdAt = entity.createdAt,
                        )
                    }

                val prefs = preferencesRepository.getSnapshot()
                // Export portable preferences only; explicitly exclude pinHash, pinSalt,
                // lockEnabled, lockTimeoutSec, and draft.
                val settings =
                    BackupSettingsDto(
                        unit = prefs.unit.name,
                        monthlyBudget = prefs.monthlyBudget?.amountVnd,
                        reminderEnabled = prefs.reminderEnabled,
                        reminderMinuteOfDay = prefs.reminderMinuteOfDay,
                        recapEnabled = prefs.recapEnabled,
                        recapMinuteOfDay = prefs.recapMinuteOfDay,
                        soundOnSave = prefs.soundOnSave,
                        hapticsEnabled = prefs.hapticsEnabled,
                        categorySuggestionEnabled = prefs.categorySuggestionEnabled,
                        hideAmountsInNotificationsWhenLocked = prefs.hideAmountsInNotificationsWhenLocked,
                        budgetAlertEnabled = prefs.budgetAlertEnabled,
                    )

                val data =
                    BackupDataV1(
                        pockets = pockets,
                        categories = categories,
                        transactions = transactions,
                        dayMarks = dayMarks,
                        settings = settings,
                    )
                val checksum = BackupChecksum.computeDataChecksum(data)
                val payload =
                    BackupPayloadV1(
                        format = BackupPayloadV1.BACKUP_FORMAT,
                        version = BackupPayloadV1.BACKUP_VERSION,
                        schemaVersion = MagicPocketDatabase.VERSION,
                        createdAt = clock.nowMillis(),
                        appVersion = appVersion,
                        checksum = checksum,
                        data = data,
                    )
                AppResult.Success(json.encodeToString(BackupPayloadV1.serializer(), payload))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.e(TAG, "BACKUP_CREATE_FAILED", e)
                AppResult.Failure(AppError.Backup(BackupError.IO_ERROR))
            }
        }

    suspend fun createEncryptedBackupJson(password: String): AppResult<String> {
        val rawJson =
            when (val res = createBackupJson()) {
                is AppResult.Success -> res.value
                is AppResult.Failure -> return res
            }
        return withContext(ioDispatcher) {
            try {
                when (val enc = BackupCrypto.encrypt(rawJson, password)) {
                    is AppResult.Success -> {
                        AppResult.Success(
                            json.encodeToString(EncryptedBackupEnvelopeV1.serializer(), enc.value),
                        )
                    }

                    is AppResult.Failure -> {
                        enc
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.e(TAG, "BACKUP_ENCRYPT_FAILED", e)
                AppResult.Failure(AppError.Backup(BackupError.IO_ERROR))
            }
        }
    }

    suspend fun exportToStream(
        outputStream: OutputStream,
        password: String? = null,
    ): AppResult<Unit> {
        val rawJson =
            when (
                val res =
                    if (password != null) {
                        createEncryptedBackupJson(password)
                    } else {
                        createBackupJson()
                    }
            ) {
                is AppResult.Success -> res.value
                is AppResult.Failure -> return res
            }
        return withContext(ioDispatcher) {
            try {
                outputStream.write(rawJson.toByteArray(Charsets.UTF_8))
                outputStream.flush()
                val now = clock.nowMillis()
                preferencesRepository.update { current ->
                    current.copy(lastBackupAtMillis = now)
                }
                AppResult.Success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.e(TAG, "BACKUP_EXPORT_IO_FAILED", e)
                AppResult.Failure(AppError.Backup(BackupError.IO_ERROR))
            }
        }
    }

    suspend fun inspectRestoreFromStream(inputStream: InputStream): AppResult<RestoreInspection> =
        withContext(ioDispatcher) {
            try {
                val content = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                inspectRestoreJson(content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.e(TAG, "BACKUP_READ_IO_FAILED", e)
                AppResult.Failure(AppError.Backup(BackupError.IO_ERROR))
            }
        }

    fun inspectRestoreJson(rawJson: String): AppResult<RestoreInspection> {
        val rootObject =
            runCatching { json.parseToJsonElement(rawJson) as? JsonObject }
                .getOrNull()
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))

        val format = (rootObject["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format == EncryptedBackupEnvelopeV1.ENCRYPTED_FORMAT) {
            val version =
                (rootObject["version"] as? JsonPrimitive)?.intOrNull
                    ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
            if (version != EncryptedBackupEnvelopeV1.ENCRYPTED_VERSION) {
                return AppResult.Failure(AppError.Backup(BackupError.UNSUPPORTED_VERSION))
            }
            val envelope =
                runCatching { json.decodeFromString(EncryptedBackupEnvelopeV1.serializer(), rawJson) }
                    .getOrNull()
                    ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
            return AppResult.Success(RestoreInspection.NeedsPassword(envelope))
        }

        return when (val res = validateAndPrepareRestore(rawJson)) {
            is AppResult.Success -> AppResult.Success(RestoreInspection.Ready(res.value))
            is AppResult.Failure -> res
        }
    }

    suspend fun decryptAndPrepareRestore(
        envelope: EncryptedBackupEnvelopeV1,
        password: String,
    ): AppResult<PreparedRestore> =
        withContext(ioDispatcher) {
            when (val decrypted = BackupCrypto.decrypt(envelope, password)) {
                is AppResult.Success -> validateAndPrepareRestore(decrypted.value)
                is AppResult.Failure -> decrypted
            }
        }

    suspend fun prepareRestoreFromStream(inputStream: InputStream): AppResult<PreparedRestore> =
        withContext(ioDispatcher) {
            try {
                val content = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                validateAndPrepareRestore(content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.e(TAG, "BACKUP_READ_IO_FAILED", e)
                AppResult.Failure(AppError.Backup(BackupError.IO_ERROR))
            }
        }

    fun validateAndPrepareRestore(rawJson: String): AppResult<PreparedRestore> {
        val rootObject =
            runCatching { json.parseToJsonElement(rawJson) as? JsonObject }
                .getOrNull()
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))

        val format = (rootObject["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format != BackupPayloadV1.BACKUP_FORMAT) {
            return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        }

        val version =
            (rootObject["version"] as? JsonPrimitive)?.intOrNull
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        if (version != BackupPayloadV1.BACKUP_VERSION) {
            return AppResult.Failure(AppError.Backup(BackupError.UNSUPPORTED_VERSION))
        }

        val schemaVersion =
            (rootObject["schemaVersion"] as? JsonPrimitive)?.intOrNull
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        if (schemaVersion <= 0) {
            return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        }
        if (schemaVersion > MagicPocketDatabase.VERSION) {
            return AppResult.Failure(AppError.Backup(BackupError.SCHEMA_TOO_NEW))
        }

        val checksum =
            (rootObject["checksum"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        if (!checksum.startsWith(BackupChecksum.PREFIX)) {
            return AppResult.Failure(AppError.Backup(BackupError.CHECKSUM_MISMATCH))
        }

        val dataElement =
            rootObject["data"] as? JsonObject
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))

        val expectedChecksum = BackupChecksum.computeDataElementChecksum(dataElement)
        if (checksum != expectedChecksum) {
            return AppResult.Failure(AppError.Backup(BackupError.CHECKSUM_MISMATCH))
        }

        val payload =
            runCatching { json.decodeFromString(BackupPayloadV1.serializer(), rawJson) }
                .getOrNull()
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))

        validateDataIntegrity(payload.data)?.let { error ->
            return AppResult.Failure(error)
        }

        val summary =
            RestoreSummary(
                createdAtMillis = payload.createdAt,
                appVersion = payload.appVersion,
                transactionCount = payload.data.transactions.size,
                pocketCount = payload.data.pockets.size,
                categoryCount = payload.data.categories.size,
                dayMarkCount = payload.data.dayMarks.size,
            )
        return AppResult.Success(PreparedRestore(summary = summary, payload = payload))
    }

    suspend fun executeRestore(prepared: PreparedRestore): AppResult<RestoreSummary> {
        val safetyBackupJson =
            when (val res = createBackupJson()) {
                is AppResult.Success -> res.value
                is AppResult.Failure -> return res
            }

        return withContext(ioDispatcher) {
            try {
                safetyBackupStore.writePreRestoreBackup(safetyBackupJson)

                val data = prepared.payload.data
                val pocketEntities =
                    data.pockets.map { dto ->
                        PocketEntity(
                            id = dto.id,
                            name = dto.name.trim(),
                            kind = dto.kind,
                            initialBalance = dto.initialBalance,
                            sortOrder = dto.sortOrder,
                            isArchived = dto.isArchived,
                            createdAt = dto.createdAt,
                        )
                    }
                val categoryEntities =
                    data.categories.map { dto ->
                        CategoryEntity(
                            id = dto.id,
                            name = dto.name.trim(),
                            iconKey = dto.iconKey,
                            colorIndex = dto.colorIndex,
                            kind = dto.kind,
                            sortOrder = dto.sortOrder,
                            isHidden = dto.isHidden,
                            createdAt = dto.createdAt,
                        )
                    }
                val dayMarkEntities =
                    data.dayMarks.map { dto ->
                        DayMarkEntity(
                            dateEpochDay = dto.dateEpochDay,
                            kind = dto.kind,
                            createdAt = dto.createdAt,
                        )
                    }
                val transactionEntities =
                    data.transactions.map { dto ->
                        TransactionEntity(
                            id = dto.id,
                            type = dto.type,
                            amount = dto.amount,
                            categoryId = dto.categoryId,
                            pocketId = dto.pocketId,
                            toPocketId = dto.toPocketId,
                            note = dto.note?.trim()?.ifEmpty { null },
                            occurredAt = dto.occurredAt,
                            createdAt = dto.createdAt,
                            updatedAt = dto.updatedAt,
                        )
                    }

                database.withTransaction {
                    transactionDao.deleteAll()
                    dayMarkDao.deleteAll()
                    categoryDao.deleteAll()
                    pocketDao.deleteAll()

                    pocketDao.insertAll(pocketEntities)
                    categoryDao.insertAll(categoryEntities)
                    dayMarkDao.insertAll(dayMarkEntities)
                    transactionDao.insertAll(transactionEntities)
                }

                val restoredSettings = prepared.payload.data.settings
                val activePocketIds = data.pockets.filter { !it.isArchived }.map { it.id }
                val firstActivePocketId = activePocketIds.firstOrNull()

                val prefsResult =
                    preferencesRepository.update { current ->
                        // Preserve local security & PIN settings (pinHash, pinSalt, lockEnabled, lockTimeoutSec)
                        val resolvedLastPocketId =
                            current.lastSelectedPocketId?.takeIf { it in activePocketIds }
                                ?: firstActivePocketId
                        val restoredUnit =
                            AmountUnit.entries.firstOrNull { it.name == restoredSettings.unit }
                                ?: AmountUnit.K
                        val restoredBudget =
                            restoredSettings.monthlyBudget
                                ?.takeIf { it in 1L..Money.MAX_AMOUNT.amountVnd }
                                ?.let(::Money)
                        current.copy(
                            unit = restoredUnit,
                            monthlyBudget = restoredBudget,
                            reminderEnabled = restoredSettings.reminderEnabled,
                            reminderMinuteOfDay = restoredSettings.reminderMinuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY),
                            recapEnabled = restoredSettings.recapEnabled,
                            recapMinuteOfDay = restoredSettings.recapMinuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY),
                            soundOnSave = restoredSettings.soundOnSave,
                            hapticsEnabled = restoredSettings.hapticsEnabled,
                            categorySuggestionEnabled = restoredSettings.categorySuggestionEnabled,
                            hideAmountsInNotificationsWhenLocked =
                                restoredSettings.hideAmountsInNotificationsWhenLocked,
                            budgetAlertEnabled = restoredSettings.budgetAlertEnabled,
                            savedEntryCount = maxOf(current.savedEntryCount, data.transactions.size),
                            draft = null,
                            budgetAlerted = emptyMap(),
                            insightsShown = emptyMap(),
                            lastSelectedPocketId = resolvedLastPocketId,
                        )
                    }
                if (prefsResult is AppResult.Failure) {
                    return@withContext prefsResult
                }

                AppResult.Success(prepared.summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.e(TAG, "RESTORE_EXECUTE_FAILED", e)
                AppResult.Failure(AppError.Backup(BackupError.IO_ERROR))
            }
        }
    }

    private fun validateDataIntegrity(data: BackupDataV1): AppError.Backup? {
        val maxAmount = Money.MAX_AMOUNT.amountVnd

        val pocketIds = HashSet<Long>(data.pockets.size)
        val pocketsById = HashMap<Long, BackupPocketDto>(data.pockets.size)
        var activePocketCount = 0
        for (pocket in data.pockets) {
            if (pocket.id <= 0L) return AppError.Backup(BackupError.INVALID_FORMAT)
            if (!pocketIds.add(pocket.id)) return AppError.Backup(BackupError.BROKEN_REFERENCE)
            if (DomainValidator.validateName(pocket.name) == null) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (PocketKind.entries.none { it.name == pocket.kind }) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (pocket.initialBalance !in -maxAmount..maxAmount) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (!pocket.isArchived) activePocketCount++
            pocketsById[pocket.id] = pocket
        }
        if (activePocketCount == 0) {
            return AppError.Backup(BackupError.BROKEN_REFERENCE)
        }

        val categoryIds = HashSet<Long>(data.categories.size)
        val categoriesById = HashMap<Long, BackupCategoryDto>(data.categories.size)
        for (category in data.categories) {
            if (category.id <= 0L) return AppError.Backup(BackupError.INVALID_FORMAT)
            if (!categoryIds.add(category.id)) return AppError.Backup(BackupError.BROKEN_REFERENCE)
            if (DomainValidator.validateName(category.name) == null) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (CategoryKind.entries.none { it.name == category.kind }) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
            categoriesById[category.id] = category
        }

        val dayMarkEpochDays = HashSet<Long>(data.dayMarks.size)
        for (mark in data.dayMarks) {
            if (!dayMarkEpochDays.add(mark.dateEpochDay)) {
                return AppError.Backup(BackupError.BROKEN_REFERENCE)
            }
            if (DayMarkKind.entries.none { it.name == mark.kind }) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
        }

        val txnIds = HashSet<Long>(data.transactions.size)
        for (tx in data.transactions) {
            if (tx.id <= 0L) return AppError.Backup(BackupError.INVALID_FORMAT)
            if (!txnIds.add(tx.id)) return AppError.Backup(BackupError.BROKEN_REFERENCE)

            val txType =
                TransactionType.entries.firstOrNull { it.name == tx.type }
                    ?: return AppError.Backup(BackupError.INVALID_FORMAT)

            if (tx.pocketId !in pocketsById) {
                return AppError.Backup(BackupError.BROKEN_REFERENCE)
            }

            if (tx.note != null && tx.note.length > NoteNormalizer.MAX_NOTE_LENGTH) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }

            when (txType) {
                TransactionType.EXPENSE -> {
                    if (tx.amount !in 1L..maxAmount) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.toPocketId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.categoryId != null) {
                        val category =
                            categoriesById[tx.categoryId]
                                ?: return AppError.Backup(BackupError.BROKEN_REFERENCE)
                        if (category.kind != CategoryKind.EXPENSE.name) {
                            return AppError.Backup(BackupError.INVALID_FORMAT)
                        }
                    }
                }

                TransactionType.INCOME -> {
                    if (tx.amount !in 1L..maxAmount) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.toPocketId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.categoryId != null) {
                        val category =
                            categoriesById[tx.categoryId]
                                ?: return AppError.Backup(BackupError.BROKEN_REFERENCE)
                        if (category.kind != CategoryKind.INCOME.name) {
                            return AppError.Backup(BackupError.INVALID_FORMAT)
                        }
                    }
                }

                TransactionType.TRANSFER -> {
                    if (tx.amount !in 1L..maxAmount) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.categoryId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    val toPocketId = tx.toPocketId ?: return AppError.Backup(BackupError.BROKEN_REFERENCE)
                    if (toPocketId !in pocketsById) return AppError.Backup(BackupError.BROKEN_REFERENCE)
                    if (toPocketId == tx.pocketId) return AppError.Backup(BackupError.INVALID_FORMAT)
                }

                TransactionType.ADJUSTMENT -> {
                    if (tx.amount == 0L || tx.amount !in -maxAmount..maxAmount) {
                        return AppError.Backup(BackupError.INVALID_FORMAT)
                    }
                    if (tx.categoryId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.toPocketId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                }
            }
        }

        val settings = data.settings
        if (AmountUnit.entries.none { it.name == settings.unit }) {
            return AppError.Backup(BackupError.INVALID_FORMAT)
        }
        val budget = settings.monthlyBudget
        if (budget != null && budget !in 1L..maxAmount) {
            return AppError.Backup(BackupError.INVALID_FORMAT)
        }

        return null
    }

    companion object {
        private const val TAG = "BackupManager"
        private const val MAX_MINUTE_OF_DAY = 23 * 60 + 59
    }
}

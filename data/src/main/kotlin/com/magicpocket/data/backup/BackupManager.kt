package com.magicpocket.data.backup

import androidx.room.withTransaction
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.dao.PocketDao
import com.magicpocket.data.db.dao.TransactionDao
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.BackupError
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
    private val transactionDao: TransactionDao,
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
                val transactions =
                    transactionDao.getAllOnce().map { entity ->
                        BackupTransactionDtoV2(
                            id = entity.id,
                            type = entity.type,
                            amount = entity.amount,
                            pocketId = entity.pocketId,
                            note = entity.note,
                            occurredAt = entity.occurredAt,
                            createdAt = entity.createdAt,
                            updatedAt = entity.updatedAt,
                        )
                    }

                val prefs = preferencesRepository.getSnapshot()
                // Export portable preferences only; explicitly exclude pinHash, pinSalt,
                // lockEnabled, lockTimeoutSec, and draft.
                val settings =
                    BackupSettingsDtoV2(
                        unit = prefs.unit.name,
                        reminderEnabled = prefs.reminderEnabled,
                        reminderMinuteOfDay = prefs.reminderMinuteOfDay,
                        soundOnSave = prefs.soundOnSave,
                        hapticsEnabled = prefs.hapticsEnabled,
                        hideAmountsInNotificationsWhenLocked = prefs.hideAmountsInNotificationsWhenLocked,
                    )

                val data =
                    BackupDataV2(
                        pockets = pockets,
                        transactions = transactions,
                        settings = settings,
                    )
                val checksum = BackupChecksum.computeDataChecksum(data)
                val payload =
                    BackupPayloadV2(
                        format = BackupPayloadV2.BACKUP_FORMAT,
                        version = BackupPayloadV2.BACKUP_VERSION,
                        schemaVersion = MagicPocketDatabase.VERSION,
                        createdAt = clock.nowMillis(),
                        appVersion = appVersion,
                        checksum = checksum,
                        data = data,
                    )
                AppResult.Success(json.encodeToString(BackupPayloadV2.serializer(), payload))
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
        if (format != BackupPayloadV2.BACKUP_FORMAT) {
            return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        }

        val version =
            (rootObject["version"] as? JsonPrimitive)?.intOrNull
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        if (version !in BackupPayloadV1.BACKUP_VERSION..BackupPayloadV2.BACKUP_VERSION) {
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

        return when (version) {
            BackupPayloadV2.BACKUP_VERSION -> prepareV2Restore(rawJson)
            BackupPayloadV1.BACKUP_VERSION -> prepareV1Restore(rawJson)
            else -> AppResult.Failure(AppError.Backup(BackupError.UNSUPPORTED_VERSION))
        }
    }

    private fun prepareV2Restore(rawJson: String): AppResult<PreparedRestore> {
        val payload =
            runCatching { json.decodeFromString(BackupPayloadV2.serializer(), rawJson) }
                .getOrNull()
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))

        validateDataIntegrityV2(payload.data)?.let { error ->
            return AppResult.Failure(error)
        }

        val summary =
            RestoreSummary(
                createdAtMillis = payload.createdAt,
                appVersion = payload.appVersion,
                transactionCount = payload.data.transactions.size,
                pocketCount = payload.data.pockets.size,
            )
        return AppResult.Success(
            PreparedRestore(
                summary = summary,
                pockets = payload.data.pockets,
                transactions = payload.data.transactions,
                settings = payload.data.settings,
            ),
        )
    }

    private fun prepareV1Restore(rawJson: String): AppResult<PreparedRestore> {
        val payload =
            runCatching { json.decodeFromString(BackupPayloadV1.serializer(), rawJson) }
                .getOrNull()
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))

        validateDataIntegrityV1(payload.data)?.let { error ->
            return AppResult.Failure(error)
        }

        val normalizedTransactions = convertV1Transactions(payload.data.transactions)
        val normalizedSettings =
            BackupSettingsDtoV2(
                unit = payload.data.settings.unit,
                reminderEnabled = payload.data.settings.reminderEnabled,
                reminderMinuteOfDay = payload.data.settings.reminderMinuteOfDay,
                soundOnSave = payload.data.settings.soundOnSave,
                hapticsEnabled = payload.data.settings.hapticsEnabled,
                hideAmountsInNotificationsWhenLocked =
                    payload.data.settings.hideAmountsInNotificationsWhenLocked,
            )
        val summary =
            RestoreSummary(
                createdAtMillis = payload.createdAt,
                appVersion = payload.appVersion,
                transactionCount = normalizedTransactions.size,
                pocketCount = payload.data.pockets.size,
            )
        return AppResult.Success(
            PreparedRestore(
                summary = summary,
                pockets = payload.data.pockets,
                transactions = normalizedTransactions,
                settings = normalizedSettings,
            ),
        )
    }

    private fun convertV1Transactions(v1Transactions: List<BackupTransactionDto>): List<BackupTransactionDtoV2> {
        var nextId = (v1Transactions.maxOfOrNull { it.id } ?: 0L) + 1L
        val result = ArrayList<BackupTransactionDtoV2>(v1Transactions.size)
        for (tx in v1Transactions) {
            if (tx.type == V1_TYPE_TRANSFER) {
                val toPocketId = tx.toPocketId ?: continue
                result +=
                    BackupTransactionDtoV2(
                        id = nextId++,
                        type = TransactionType.ADJUSTMENT.name,
                        amount = -tx.amount,
                        pocketId = tx.pocketId,
                        note = tx.note,
                        occurredAt = tx.occurredAt,
                        createdAt = tx.createdAt,
                        updatedAt = tx.updatedAt,
                    )
                result +=
                    BackupTransactionDtoV2(
                        id = nextId++,
                        type = TransactionType.ADJUSTMENT.name,
                        amount = tx.amount,
                        pocketId = toPocketId,
                        note = tx.note,
                        occurredAt = tx.occurredAt,
                        createdAt = tx.createdAt,
                        updatedAt = tx.updatedAt,
                    )
            } else {
                result +=
                    BackupTransactionDtoV2(
                        id = tx.id,
                        type = tx.type,
                        amount = tx.amount,
                        pocketId = tx.pocketId,
                        note = tx.note,
                        occurredAt = tx.occurredAt,
                        createdAt = tx.createdAt,
                        updatedAt = tx.updatedAt,
                    )
            }
        }
        return result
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

                val pocketEntities =
                    prepared.pockets.map { dto ->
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
                val transactionEntities =
                    prepared.transactions.map { dto ->
                        TransactionEntity(
                            id = dto.id,
                            type = dto.type,
                            amount = dto.amount,
                            pocketId = dto.pocketId,
                            note = dto.note?.trim()?.ifEmpty { null },
                            occurredAt = dto.occurredAt,
                            createdAt = dto.createdAt,
                            updatedAt = dto.updatedAt,
                        )
                    }

                database.withTransaction {
                    transactionDao.deleteAll()
                    pocketDao.deleteAll()

                    pocketDao.insertAll(pocketEntities)
                    transactionDao.insertAll(transactionEntities)
                }

                val restoredSettings = prepared.settings
                val activePocketIds = prepared.pockets.filter { !it.isArchived }.map { it.id }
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
                        current.copy(
                            unit = restoredUnit,
                            reminderEnabled = restoredSettings.reminderEnabled,
                            reminderMinuteOfDay = restoredSettings.reminderMinuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY),
                            soundOnSave = restoredSettings.soundOnSave,
                            hapticsEnabled = restoredSettings.hapticsEnabled,
                            hideAmountsInNotificationsWhenLocked =
                                restoredSettings.hideAmountsInNotificationsWhenLocked,
                            savedEntryCount = maxOf(current.savedEntryCount, prepared.transactions.size),
                            draft = null,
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

    private fun validateDataIntegrityV2(data: BackupDataV2): AppError.Backup? {
        val maxAmount = Money.MAX_AMOUNT.amountVnd
        val pocketsById =
            validatePockets(data.pockets, maxAmount)
                .let { (map, error) -> if (error != null) return error else map }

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
                TransactionType.EXPENSE,
                TransactionType.INCOME,
                -> {
                    if (tx.amount !in 1L..maxAmount) return AppError.Backup(BackupError.INVALID_FORMAT)
                }

                TransactionType.ADJUSTMENT -> {
                    if (tx.amount == 0L || tx.amount !in -maxAmount..maxAmount) {
                        return AppError.Backup(BackupError.INVALID_FORMAT)
                    }
                }
            }
        }

        if (AmountUnit.entries.none { it.name == data.settings.unit }) {
            return AppError.Backup(BackupError.INVALID_FORMAT)
        }

        return null
    }

    private fun validateDataIntegrityV1(data: BackupDataV1): AppError.Backup? {
        val maxAmount = Money.MAX_AMOUNT.amountVnd
        val pocketsById =
            validatePockets(data.pockets, maxAmount)
                .let { (map, error) -> if (error != null) return error else map }

        val categoryIds = HashSet<Long>(data.categories.size)
        val categoriesById = HashMap<Long, BackupCategoryDto>(data.categories.size)
        for (category in data.categories) {
            if (category.id <= 0L) return AppError.Backup(BackupError.INVALID_FORMAT)
            if (!categoryIds.add(category.id)) return AppError.Backup(BackupError.BROKEN_REFERENCE)
            if (DomainValidator.validateName(category.name) == null) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (category.kind != V1_TYPE_EXPENSE && category.kind != V1_TYPE_INCOME) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
            categoriesById[category.id] = category
        }

        val dayMarkEpochDays = HashSet<Long>(data.dayMarks.size)
        for (mark in data.dayMarks) {
            if (!dayMarkEpochDays.add(mark.dateEpochDay)) {
                return AppError.Backup(BackupError.BROKEN_REFERENCE)
            }
            if (mark.kind != V1_DAY_MARK_NO_SPEND) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }
        }

        val txnIds = HashSet<Long>(data.transactions.size)
        for (tx in data.transactions) {
            if (tx.id <= 0L) return AppError.Backup(BackupError.INVALID_FORMAT)
            if (!txnIds.add(tx.id)) return AppError.Backup(BackupError.BROKEN_REFERENCE)

            if (tx.pocketId !in pocketsById) {
                return AppError.Backup(BackupError.BROKEN_REFERENCE)
            }

            if (tx.note != null && tx.note.length > NoteNormalizer.MAX_NOTE_LENGTH) {
                return AppError.Backup(BackupError.INVALID_FORMAT)
            }

            when (tx.type) {
                V1_TYPE_EXPENSE -> {
                    if (tx.amount !in 1L..maxAmount) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.toPocketId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.categoryId != null) {
                        val category =
                            categoriesById[tx.categoryId]
                                ?: return AppError.Backup(BackupError.BROKEN_REFERENCE)
                        if (category.kind != V1_TYPE_EXPENSE) {
                            return AppError.Backup(BackupError.INVALID_FORMAT)
                        }
                    }
                }

                V1_TYPE_INCOME -> {
                    if (tx.amount !in 1L..maxAmount) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.toPocketId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.categoryId != null) {
                        val category =
                            categoriesById[tx.categoryId]
                                ?: return AppError.Backup(BackupError.BROKEN_REFERENCE)
                        if (category.kind != V1_TYPE_INCOME) {
                            return AppError.Backup(BackupError.INVALID_FORMAT)
                        }
                    }
                }

                V1_TYPE_TRANSFER -> {
                    if (tx.amount !in 1L..maxAmount) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.categoryId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    val toPocketId = tx.toPocketId ?: return AppError.Backup(BackupError.BROKEN_REFERENCE)
                    if (toPocketId !in pocketsById) return AppError.Backup(BackupError.BROKEN_REFERENCE)
                    if (toPocketId == tx.pocketId) return AppError.Backup(BackupError.INVALID_FORMAT)
                }

                V1_TYPE_ADJUSTMENT -> {
                    if (tx.amount == 0L || tx.amount !in -maxAmount..maxAmount) {
                        return AppError.Backup(BackupError.INVALID_FORMAT)
                    }
                    if (tx.categoryId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                    if (tx.toPocketId != null) return AppError.Backup(BackupError.INVALID_FORMAT)
                }

                else -> {
                    return AppError.Backup(BackupError.INVALID_FORMAT)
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

    private fun validatePockets(
        pockets: List<BackupPocketDto>,
        maxAmount: Long,
    ): Pair<Map<Long, BackupPocketDto>, AppError.Backup?> {
        val pocketIds = HashSet<Long>(pockets.size)
        val pocketsById = HashMap<Long, BackupPocketDto>(pockets.size)
        var activePocketCount = 0
        for (pocket in pockets) {
            if (pocket.id <= 0L) return emptyMap<Long, BackupPocketDto>() to AppError.Backup(BackupError.INVALID_FORMAT)
            if (!pocketIds.add(pocket.id)) {
                return emptyMap<Long, BackupPocketDto>() to AppError.Backup(BackupError.BROKEN_REFERENCE)
            }
            if (DomainValidator.validateName(pocket.name) == null) {
                return emptyMap<Long, BackupPocketDto>() to AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (PocketKind.entries.none { it.name == pocket.kind }) {
                return emptyMap<Long, BackupPocketDto>() to AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (pocket.initialBalance !in -maxAmount..maxAmount) {
                return emptyMap<Long, BackupPocketDto>() to AppError.Backup(BackupError.INVALID_FORMAT)
            }
            if (!pocket.isArchived) activePocketCount++
            pocketsById[pocket.id] = pocket
        }
        if (activePocketCount == 0) {
            return emptyMap<Long, BackupPocketDto>() to AppError.Backup(BackupError.BROKEN_REFERENCE)
        }
        return pocketsById to null
    }

    companion object {
        private const val TAG = "BackupManager"
        private const val MAX_MINUTE_OF_DAY = 23 * 60 + 59
        private const val V1_TYPE_EXPENSE = "EXPENSE"
        private const val V1_TYPE_INCOME = "INCOME"
        private const val V1_TYPE_TRANSFER = "TRANSFER"
        private const val V1_TYPE_ADJUSTMENT = "ADJUSTMENT"
        private const val V1_DAY_MARK_NO_SPEND = "NO_SPEND"
    }
}

package com.magicpocket.data.backup

import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.domain.model.AmountUnit
import kotlinx.serialization.Serializable

@Serializable
data class BackupPayloadV2(
    val format: String = BACKUP_FORMAT,
    val version: Int = BACKUP_VERSION,
    val schemaVersion: Int = MagicPocketDatabase.VERSION,
    val createdAt: Long,
    val appVersion: String,
    val checksum: String,
    val data: BackupDataV2,
) {
    companion object {
        const val BACKUP_FORMAT = "magicpocket-backup"
        const val BACKUP_VERSION = 2
    }
}

@Serializable
data class BackupDataV2(
    val pockets: List<BackupPocketDto> = emptyList(),
    val transactions: List<BackupTransactionDtoV2> = emptyList(),
    val settings: BackupSettingsDtoV2 = BackupSettingsDtoV2(),
)

@Serializable
data class BackupPocketDto(
    val id: Long,
    val name: String,
    val kind: String,
    val initialBalance: Long = 0L,
    val sortOrder: Int,
    val isArchived: Boolean = false,
    val createdAt: Long,
)

@Serializable
data class BackupTransactionDtoV2(
    val id: Long,
    val type: String,
    val amount: Long,
    val pocketId: Long,
    val note: String? = null,
    val occurredAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupSettingsDtoV2(
    val unit: String = AmountUnit.K.name,
    val reminderEnabled: Boolean = false,
    val reminderMinuteOfDay: Int = 21 * 60,
    val soundOnSave: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val hideAmountsInNotificationsWhenLocked: Boolean = true,
)

@Serializable
data class BackupPayloadV1(
    val format: String = BackupPayloadV2.BACKUP_FORMAT,
    val version: Int = BACKUP_VERSION,
    val schemaVersion: Int = 1,
    val createdAt: Long,
    val appVersion: String,
    val checksum: String,
    val data: BackupDataV1,
) {
    companion object {
        const val BACKUP_VERSION = 1
    }
}

@Serializable
data class BackupDataV1(
    val pockets: List<BackupPocketDto> = emptyList(),
    val categories: List<BackupCategoryDto> = emptyList(),
    val transactions: List<BackupTransactionDto> = emptyList(),
    val dayMarks: List<BackupDayMarkDto> = emptyList(),
    val settings: BackupSettingsDto = BackupSettingsDto(),
)

@Serializable
data class BackupCategoryDto(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorIndex: Int,
    val kind: String,
    val sortOrder: Int,
    val isHidden: Boolean = false,
    val createdAt: Long,
)

@Serializable
data class BackupTransactionDto(
    val id: Long,
    val type: String,
    val amount: Long,
    val categoryId: Long? = null,
    val pocketId: Long,
    val toPocketId: Long? = null,
    val note: String? = null,
    val occurredAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupDayMarkDto(
    val dateEpochDay: Long,
    val kind: String,
    val createdAt: Long,
)

@Serializable
data class BackupSettingsDto(
    val unit: String = AmountUnit.K.name,
    val monthlyBudget: Long? = null,
    val reminderEnabled: Boolean = false,
    val reminderMinuteOfDay: Int = 21 * 60,
    val recapEnabled: Boolean = false,
    val recapMinuteOfDay: Int = 20 * 60,
    val soundOnSave: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val categorySuggestionEnabled: Boolean = true,
    val hideAmountsInNotificationsWhenLocked: Boolean = true,
    val budgetAlertEnabled: Boolean = true,
)

data class RestoreSummary(
    val createdAtMillis: Long,
    val appVersion: String,
    val transactionCount: Int,
    val pocketCount: Int,
)

data class PreparedRestore(
    val summary: RestoreSummary,
    val pockets: List<BackupPocketDto>,
    val transactions: List<BackupTransactionDtoV2>,
    val settings: BackupSettingsDtoV2,
)

@Serializable
data class EncryptedBackupEnvelopeV1(
    val format: String = ENCRYPTED_FORMAT,
    val version: Int = ENCRYPTED_VERSION,
    val kdf: String = KDF_PBKDF2_SHA256,
    val iterations: Int = DEFAULT_ITERATIONS,
    val cipher: String = CIPHER_AES_GCM,
    val saltBase64: String,
    val nonceBase64: String,
    val ciphertextBase64: String,
) {
    companion object {
        const val ENCRYPTED_FORMAT = "magicpocket-encrypted-backup"
        const val ENCRYPTED_VERSION = 1
        const val KDF_PBKDF2_SHA256 = "PBKDF2WithHmacSHA256"
        const val CIPHER_AES_GCM = "AES/GCM/NoPadding"
        const val DEFAULT_ITERATIONS = 120_000
    }
}

sealed interface RestoreInspection {
    data class Ready(
        val prepared: PreparedRestore,
    ) : RestoreInspection

    data class NeedsPassword(
        val envelope: EncryptedBackupEnvelopeV1,
    ) : RestoreInspection
}

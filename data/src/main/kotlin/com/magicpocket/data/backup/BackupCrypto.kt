package com.magicpocket.data.backup

import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.BackupError
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    const val MIN_PASSWORD_LENGTH = 6
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 2_000_000

    private val secureRandom = SecureRandom()

    fun encrypt(
        plaintextJson: String,
        password: String,
    ): AppResult<EncryptedBackupEnvelopeV1> {
        if (password.length < MIN_PASSWORD_LENGTH) {
            return AppResult.Failure(AppError.Backup(BackupError.PASSWORD_REQUIRED))
        }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val nonce = ByteArray(NONCE_BYTES).also { secureRandom.nextBytes(it) }
        val iterations = EncryptedBackupEnvelopeV1.DEFAULT_ITERATIONS
        val keyBytes = deriveKey(password.toCharArray(), salt, iterations)
        return try {
            val cipher = Cipher.getInstance(EncryptedBackupEnvelopeV1.CIPHER_AES_GCM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, nonce))
            val ciphertext = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))
            val encoder = Base64.getEncoder()
            AppResult.Success(
                EncryptedBackupEnvelopeV1(
                    format = EncryptedBackupEnvelopeV1.ENCRYPTED_FORMAT,
                    version = EncryptedBackupEnvelopeV1.ENCRYPTED_VERSION,
                    kdf = EncryptedBackupEnvelopeV1.KDF_PBKDF2_SHA256,
                    iterations = iterations,
                    cipher = EncryptedBackupEnvelopeV1.CIPHER_AES_GCM,
                    saltBase64 = encoder.encodeToString(salt),
                    nonceBase64 = encoder.encodeToString(nonce),
                    ciphertextBase64 = encoder.encodeToString(ciphertext),
                ),
            )
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decrypt(
        envelope: EncryptedBackupEnvelopeV1,
        password: String,
    ): AppResult<String> {
        if (envelope.format != EncryptedBackupEnvelopeV1.ENCRYPTED_FORMAT) {
            return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        }
        if (envelope.version != EncryptedBackupEnvelopeV1.ENCRYPTED_VERSION) {
            return AppResult.Failure(AppError.Backup(BackupError.UNSUPPORTED_VERSION))
        }
        if (envelope.kdf != EncryptedBackupEnvelopeV1.KDF_PBKDF2_SHA256 ||
            envelope.cipher != EncryptedBackupEnvelopeV1.CIPHER_AES_GCM ||
            envelope.iterations !in MIN_ITERATIONS..MAX_ITERATIONS
        ) {
            return AppResult.Failure(AppError.Backup(BackupError.UNSUPPORTED_VERSION))
        }
        if (password.isEmpty()) {
            return AppResult.Failure(AppError.Backup(BackupError.WRONG_PASSWORD))
        }

        val decoder = Base64.getDecoder()
        val salt =
            runCatching { decoder.decode(envelope.saltBase64) }
                .getOrNull()
                ?.takeIf { it.size == SALT_BYTES }
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        val nonce =
            runCatching { decoder.decode(envelope.nonceBase64) }
                .getOrNull()
                ?.takeIf { it.size == NONCE_BYTES }
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        val ciphertext =
            runCatching { decoder.decode(envelope.ciphertextBase64) }
                .getOrNull()
                ?.takeIf { it.size > GCM_TAG_BITS / 8 }
                ?: return AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))

        val keyBytes = deriveKey(password.toCharArray(), salt, envelope.iterations)
        return try {
            val cipher = Cipher.getInstance(EncryptedBackupEnvelopeV1.CIPHER_AES_GCM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, nonce))
            val plaintext = cipher.doFinal(ciphertext)
            AppResult.Success(String(plaintext, Charsets.UTF_8))
        } catch (_: AEADBadTagException) {
            AppResult.Failure(AppError.Backup(BackupError.WRONG_PASSWORD))
        } catch (_: Exception) {
            AppResult.Failure(AppError.Backup(BackupError.INVALID_FORMAT))
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun deriveKey(
        passwordChars: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(passwordChars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory
                .getInstance(EncryptedBackupEnvelopeV1.KDF_PBKDF2_SHA256)
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }
}

package com.magicpocket.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class HashedPin(
    val hashBase64: String,
    val saltBase64: String,
)

object PinHasher {
    const val ITERATIONS = 100_000
    const val SALT_BYTES = 16
    const val KEY_LENGTH_BITS = 256
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    fun hashPin(pin: String): HashedPin {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = deriveKey(pin.toCharArray(), salt)
        val encoder = Base64.getEncoder()
        return HashedPin(
            hashBase64 = encoder.encodeToString(hash),
            saltBase64 = encoder.encodeToString(salt),
        )
    }

    fun hashPinWithSalt(
        pin: String,
        saltBase64: String,
    ): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val hash = deriveKey(pin.toCharArray(), salt)
        return Base64.getEncoder().encodeToString(hash)
    }

    fun verifyPin(
        pin: String,
        expectedHashBase64: String,
        saltBase64: String,
    ): Boolean {
        if (pin.isEmpty() || expectedHashBase64.isEmpty() || saltBase64.isEmpty()) {
            return false
        }
        return runCatching {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(saltBase64)
            val expectedHash = decoder.decode(expectedHashBase64)
            val actualHash = deriveKey(pin.toCharArray(), salt)
            MessageDigest.isEqual(actualHash, expectedHash)
        }.getOrDefault(false)
    }

    private fun deriveKey(
        pinChars: CharArray,
        salt: ByteArray,
    ): ByteArray {
        val spec = PBEKeySpec(pinChars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

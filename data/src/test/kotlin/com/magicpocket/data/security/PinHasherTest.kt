package com.magicpocket.data.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test
    fun `hashPin produces unique salts and verifies matching pin while rejecting mismatches`() {
        val hashed1 = PinHasher.hashPin("2468")
        val hashed2 = PinHasher.hashPin("2468")

        assertNotEquals(hashed1.saltBase64, hashed2.saltBase64)
        assertNotEquals(hashed1.hashBase64, hashed2.hashBase64)

        assertTrue(PinHasher.verifyPin("2468", hashed1.hashBase64, hashed1.saltBase64))
        assertTrue(PinHasher.verifyPin("2468", hashed2.hashBase64, hashed2.saltBase64))

        assertFalse(PinHasher.verifyPin("1357", hashed1.hashBase64, hashed1.saltBase64))
        assertFalse(PinHasher.verifyPin("", hashed1.hashBase64, hashed1.saltBase64))
        assertFalse(PinHasher.verifyPin("2468", "", hashed1.saltBase64))
        assertFalse(PinHasher.verifyPin("2468", hashed1.hashBase64, "not-valid-base64!!!"))
    }
}

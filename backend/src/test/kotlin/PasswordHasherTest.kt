package com.orderflow

import com.orderflow.auth.PasswordHasher
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordHasherTest {

    @Test
    fun correctPasswordIsAccepted() {
        val password = "TestPassword123!"
        val hash = PasswordHasher.hash(password)

        assertTrue(
            PasswordHasher.verify(password, hash)
        )
    }

    @Test
    fun incorrectPasswordIsRejected() {
        val hash = PasswordHasher.hash("TestPassword123!")

        assertFalse(
            PasswordHasher.verify("WrongPassword", hash)
        )
    }

    @Test
    fun samePasswordProducesDifferentHashes() {
        val password = "TestPassword123!"

        val firstHash = PasswordHasher.hash(password)
        val secondHash = PasswordHasher.hash(password)

        assertNotEquals(firstHash, secondHash)
    }

    @Test
    fun hashIsDifferentFromOriginalPassword() {
        val password = "TestPassword123!"
        val hash = PasswordHasher.hash(password)

        assertNotEquals(password, hash)
    }

    @Test
    fun invalidHashIsRejected() {
        assertFalse(
            PasswordHasher.verify(
                "TestPassword123!",
                "invalid_hash"
            )
        )
    }

    @Test
    fun emptyHashIsRejected() {
        assertFalse(
            PasswordHasher.verify("TestPassword123!", "")
        )
    }
}

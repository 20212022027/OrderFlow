package com.orderflow.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordHasher {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 600_000
    private const val SALT_LENGTH = 16
    private const val KEY_LENGTH = 256

    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(SALT_LENGTH)
        random.nextBytes(salt)

        val hashed = deriveKey(password, salt)

        val encoder = Base64.getEncoder()

        return listOf(
            "pbkdf2-sha256",
            ITERATIONS.toString(),
            encoder.encodeToString(salt),
            encoder.encodeToString(hashed)
        ).joinToString("$")
    }

    fun verify(password: String, storedHash: String): Boolean {
        return try {
            val parts = storedHash.split('$')

            if (parts.size != 4 ||
                parts[0] != "pbkdf2-sha256" ||
                parts[1] != ITERATIONS.toString()
            ) {
                return false
            }

            val decoder = Base64.getDecoder()

            val salt = decoder.decode(parts[2])
            val expectedHash = decoder.decode(parts[3])

            if (salt.size != SALT_LENGTH ||
                expectedHash.size != KEY_LENGTH / 8
            ) {
                return false
            }

            val actualHash = deriveKey(password, salt)

            MessageDigest.isEqual(expectedHash, actualHash)

        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun deriveKey(
        password: String,
        salt: ByteArray
    ): ByteArray {

        val chars = password.toCharArray()

        val spec = PBEKeySpec(
            chars,
            salt,
            ITERATIONS,
            KEY_LENGTH
        )

        return try {
            SecretKeyFactory
                .getInstance(ALGORITHM)
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}

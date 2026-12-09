
package com.example.orderflow.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureTokenStorage(context: Context) {

    private val preferences =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    private fun getKeyStore(): KeyStore {
        return KeyStore.getInstance(ANDROID_KEYSTORE).apply {
            load(null)
        }
    }

    private fun getOrCreateKey(): SecretKey {

        val existingKey = getKeyStore()
            .getKey(KEY_ALIAS, null) as? SecretKey

        if (existingKey != null) {
            return existingKey
        }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )

        val keySpec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(
                KeyProperties.ENCRYPTION_PADDING_NONE
            )
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        keyGenerator.init(keySpec)

        return keyGenerator.generateKey()
    }

    suspend fun saveSession(session: StoredSession) {
        withContext(Dispatchers.IO) {
            synchronized(storageLock) {

                require(session.accessToken.isNotBlank()) {
                    "Access token must not be empty"
                }

                require(!session.isExpired()) {
                    "Cannot save an expired session"
                }

                val json = JSONObject().apply {
                    put("accessToken", session.accessToken)
                    put("expiresAt", session.expiresAt)
                }

                val cipher = Cipher.getInstance(
                    TRANSFORMATION
                )

                cipher.init(
                    Cipher.ENCRYPT_MODE,
                    getOrCreateKey()
                )

                val encrypted = cipher.doFinal(
                    json.toString().toByteArray(Charsets.UTF_8)
                )

                val iv = Base64.encodeToString(
                    cipher.iv,
                    Base64.NO_WRAP
                )

                val encryptedSession = Base64.encodeToString(
                    encrypted,
                    Base64.NO_WRAP
                )

                check(
                    preferences.edit()
                        .putString(KEY_SESSION, encryptedSession)
                        .putString(KEY_IV, iv)
                        .commit()
                ) {
                    "Failed to save session"
                }
            }
        }
    }

    suspend fun getSession(): StoredSession? {
        return withContext(Dispatchers.IO) {
            synchronized(storageLock) {

                try {

                    val encryptedSession =
                        preferences.getString(KEY_SESSION, null)

                    val savedIv =
                        preferences.getString(KEY_IV, null)

                    if (encryptedSession == null ||
                        savedIv == null
                    ) {
                        clearInternal()
                        return@synchronized null
                    }

                    val secretKey = getKeyStore()
                        .getKey(KEY_ALIAS, null) as? SecretKey

                    if (secretKey == null) {
                        clearInternal()
                        return@synchronized null
                    }

                    val encryptedBytes = Base64.decode(
                        encryptedSession,
                        Base64.NO_WRAP
                    )

                    val iv = Base64.decode(
                        savedIv,
                        Base64.NO_WRAP
                    )

                    val cipher = Cipher.getInstance(
                        TRANSFORMATION
                    )

                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        secretKey,
                        GCMParameterSpec(128, iv)
                    )

                    val decryptedBytes = cipher.doFinal(
                        encryptedBytes
                    )

                    val json = JSONObject(
                        String(decryptedBytes, Charsets.UTF_8)
                    )

                    val session = StoredSession(
                        accessToken = json.getString("accessToken"),
                        expiresAt = json.getLong("expiresAt")
                    )

                    if (session.accessToken.isBlank() ||
                        session.isExpired()
                    ) {
                        clearInternal()
                        null
                    } else {
                        session
                    }

                } catch (e: Exception) {

                    clearInternal()

                    null
                }
            }
        }
    }

    suspend fun clearSession() {
        withContext(Dispatchers.IO) {
            synchronized(storageLock) {
                clearInternal()
            }
        }
    }

    private fun clearInternal() {
        check(preferences.edit().clear().commit()) {
            "Failed to clear session"
        }
    }

    private companion object {

        const val ANDROID_KEYSTORE = "AndroidKeyStore"

        const val KEY_ALIAS = "orderflow_session_key"

        const val PREFS_NAME = "orderflow_secure_session"

        const val KEY_SESSION = "encrypted_session"

        const val KEY_IV = "session_iv"

        const val TRANSFORMATION = "AES/GCM/NoPadding"

        val storageLock = Any()
    }
}

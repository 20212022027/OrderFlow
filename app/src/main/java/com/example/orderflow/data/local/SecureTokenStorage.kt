
package com.example.orderflow.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureTokenStorage(context: Context) {
    private val pushContext = context.applicationContext

    suspend fun withPushSession(binding: String, action: () -> Unit) = withContext(Dispatchers.IO) {
        synchronized(storageLock) {
            val current = readSessionLocked()
            if (current != null && com.example.orderflow.push.PushRules.matches(current.accessToken,current.expiresAt,binding,System.currentTimeMillis())) action()
        }
    }

    private val preferences =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    private val _sessionInvalidated =
        MutableStateFlow(false)

    val sessionInvalidated: StateFlow<Boolean> =
        _sessionInvalidated.asStateFlow()


    private fun getKeyStore(): KeyStore {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
        keyStore.load(null)
        return keyStore
    }


    private fun getOrCreateKey(): SecretKey {

        val existingKey = getKeyStore()
            .getKey(KEY_ALIAS, null) as? SecretKey

        if (existingKey != null) {
            return existingKey
        }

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

        return KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        ).apply {
            init(keySpec)
        }.generateKey()
    }


    suspend fun saveSession(session: StoredSession) = withContext(Dispatchers.IO) {
        synchronized(storageLock) { writeSessionLocked(session) }
    }

    suspend fun renewIfCurrent(previous: StoredSession, next: StoredSession): Boolean = withContext(Dispatchers.IO) {
        synchronized(storageLock) {
            val current = readSessionLocked()
            if (current == null || current.accessToken != previous.accessToken || current.expiresAt != previous.expiresAt) false
            else { writeSessionLocked(next); true }
        }
    }

    private fun writeSessionLocked(session: StoredSession) {
    require(session.accessToken.isNotBlank()) {
        "Access token must not be empty"
    }

    require(!session.isExpired()) {
        "Cannot save an expired session"
    }

    val payload = JSONObject()
        .put("accessToken", session.accessToken)
        .put("expiresAt", session.expiresAt)

    val cipher = Cipher.getInstance(
        TRANSFORMATION
    )

    cipher.init(
        Cipher.ENCRYPT_MODE,
        getOrCreateKey()
    )

    val encrypted = cipher.doFinal(
        payload.toString()
            .toByteArray(Charsets.UTF_8)
    )

    val saved = preferences.edit()
        .putString(
            KEY_SESSION,
            Base64.encodeToString(
                encrypted,
                Base64.NO_WRAP
            )
        )
        .putString(
            KEY_IV,
            Base64.encodeToString(
                cipher.iv,
                Base64.NO_WRAP
            )
        )
        .commit()

    check(saved) {
        "Failed to save session"
    }

    _sessionInvalidated.value = false
    }


    suspend fun getSession(): StoredSession? {

        return withContext(Dispatchers.IO) {

            synchronized(storageLock) {

                val session = readSessionLocked()

                if (session == null) {
                    _sessionInvalidated.value = true
                }

                session
            }
        }
    }


    private fun readSessionLocked(): StoredSession? {

        val session = try {

            val encryptedSession =
                preferences.getString(KEY_SESSION, null)

            val savedIv =
                preferences.getString(KEY_IV, null)

            val secretKey = getKeyStore()
                .getKey(KEY_ALIAS, null) as? SecretKey

            if (
                encryptedSession == null ||
                savedIv == null ||
                secretKey == null
            ) {

                null

            } else {

                val cipher = Cipher.getInstance(
                    TRANSFORMATION
                )

                cipher.init(
                    Cipher.DECRYPT_MODE,
                    secretKey,
                    GCMParameterSpec(
                        128,
                        Base64.decode(
                            savedIv,
                            Base64.NO_WRAP
                        )
                    )
                )

                val decrypted = cipher.doFinal(
                    Base64.decode(
                        encryptedSession,
                        Base64.NO_WRAP
                    )
                )

                val json = JSONObject(
                    String(decrypted, Charsets.UTF_8)
                )

                StoredSession(
                    accessToken =
                        json.getString("accessToken"),
                    expiresAt =
                        json.getLong("expiresAt")
                )
            }

        } catch (e: Exception) {

            null
        }

        if (
            session == null ||
            session.accessToken.isBlank() ||
            session.isExpired()
        ) {

            clearInternal()
            return null
        }

        return session
    }


    suspend fun clearSessionIfCurrent(
        rejectedSession: StoredSession
    ) {

        withContext(Dispatchers.IO) {

            synchronized(storageLock) {

                val currentSession = readSessionLocked()

                if (currentSession == null) {

                    _sessionInvalidated.value = true

                } else if (
                    currentSession.accessToken ==
                    rejectedSession.accessToken &&
                    currentSession.expiresAt ==
                    rejectedSession.expiresAt
                ) {

                    clearInternal()

                    _sessionInvalidated.value = true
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
        com.example.orderflow.push.PushClient.cancelAlerts(pushContext)

        check(preferences.edit().clear().commit()) {
            "Failed to clear session"
        }
    }


    private companion object {

        const val ANDROID_KEYSTORE =
            "AndroidKeyStore"

        const val KEY_ALIAS =
            "orderflow_session_key"

        const val PREFS_NAME =
            "orderflow_secure_session"

        const val KEY_SESSION =
            "encrypted_session"

        const val KEY_IV =
            "session_iv"

        const val TRANSFORMATION =
            "AES/GCM/NoPadding"

        val storageLock = Any()
    }
}

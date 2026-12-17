package com.example.orderflow.push

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.example.orderflow.data.local.SecureTokenStorage
import com.example.orderflow.data.remote.api.PushDeviceDto
import com.example.orderflow.data.remote.network.ApiClient
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

object PushClient {
    private val lock = Mutex()
    fun configured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()
    fun allowed(context: Context): Boolean = (Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    private fun prefs(context: Context) = context.getSharedPreferences("orderflow_push",Context.MODE_PRIVATE)
    suspend fun register(context: Context, replacement: String? = null) = lock.withLock {
        if(!configured(context) || !allowed(context)) return@withLock
        try {
            withTimeoutOrNull(12_000) {
                val storage = SecureTokenStorage(context)
                val session = storage.getSession() ?: return@withTimeoutOrNull
                FirebaseMessaging.getInstance().isAutoInitEnabled = true
                val token = replacement ?: suspendCancellableCoroutine<String?> { cont ->
                    FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                        if(cont.isActive) cont.resume(if(task.isSuccessful) task.result else null)
                    }
                } ?: return@withTimeoutOrNull
                if(storage.getSession()?.accessToken != session.accessToken) return@withTimeoutOrNull
                val response = ApiClient.notificationsApi.registerPush("Bearer ${session.accessToken}",PushDeviceDto(token))
                if (!response.isSuccessful) android.util.Log.w("OrderFlowPush", "Registration HTTP ${response.code()}")
                if(response.isSuccessful && storage.getSession()?.accessToken==session.accessToken) {
                    val previous = prefs(context).getString("token",null)
                    prefs(context).edit().putString("token",token).apply()
                    if (previous != null && previous != token) {
                        ApiClient.notificationsApi.removePush("Bearer ${session.accessToken}",PushDeviceDto(previous))
                    }
                }
            }
        } catch(e: CancellationException) { throw e } catch(_: Exception) { android.util.Log.w("OrderFlowPush", "Registration failed; will retry") }
    }
    suspend fun unregister(context: Context, jwt: String) = lock.withLock {
        val token=prefs(context).getString("token",null) ?: return@withLock
        try {
            withTimeoutOrNull(3_000) { ApiClient.notificationsApi.removePush("Bearer $jwt",PushDeviceDto(token)) }
        } catch(e: CancellationException) { throw e } catch(_: Exception) { /* session binding still blocks stale alerts */ }
        finally { prefs(context).edit().remove("token").apply() }
    }
    fun cancelAlerts(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancelAll() }
    }
}

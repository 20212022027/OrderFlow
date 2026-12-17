package com.example.orderflow.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.orderflow.MainActivity
import com.example.orderflow.data.local.SecureTokenStorage
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import java.util.UUID

class OrderFlowMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // Retry also happens whenever the authenticated app is resumed.
        runBlocking { PushClient.register(applicationContext,token) }
    }
    override fun onMessageReceived(message: RemoteMessage) {
        val binding = message.data["binding"] ?: return
        val rawId = message.data["notificationId"] ?: return
        val id = runCatching { UUID.fromString(rawId).toString() }.getOrNull() ?: return
        if(!PushClient.allowed(this)) return
        runBlocking {
            SecureTokenStorage(applicationContext).withPushSession(binding) {
                val prefs=getSharedPreferences("orderflow_push",MODE_PRIVATE)
                val receipt="$binding:$id"
                val seen=prefs.getString("seen",null)?.split(',').orEmpty()
                if (receipt in seen) return@withPushSession
                val manager=getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel("orderflow_updates","OrderFlow updates",NotificationManager.IMPORTANCE_DEFAULT))
                val intent=Intent(this@OrderFlowMessagingService,MainActivity::class.java)
                    .setAction("com.example.orderflow.OPEN_NOTIFICATIONS")
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("pushBinding",binding)
                val pending=PendingIntent.getActivity(this@OrderFlowMessagingService,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val copy = pushCopy(message.data["eventType"])
                val notification=NotificationCompat.Builder(this@OrderFlowMessagingService,"orderflow_updates")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(copy.first)
                    .setContentText(copy.second)
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setContentIntent(pending).setAutoCancel(true).setOnlyAlertOnce(true).build()
                // Stable tag means a retry updates the same system notification rather than adding a second one.
                manager.notify(id,1,notification)
                prefs.edit().putString("seen",(seen+receipt).takeLast(200).joinToString(",")).apply()
            }
        }
    }
}

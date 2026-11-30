package com.example.finditcampus.data.remote

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.MainActivity
import com.example.finditcampus.R
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FindItMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        serviceScope.launch {
            try {
                FirebaseAuthRepository.getInstance().updateFcmToken(token)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update refreshed FCM token", e)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val messageId = remoteMessage.messageId
        if (!messageId.isNullOrBlank() && isDuplicateMessage(messageId)) {
            Log.d(TAG, "Skipping duplicate FCM message: $messageId")
            return
        }

        val data = remoteMessage.data
        val title = remoteMessage.notification?.title
            ?: data["title"]
            ?: "FindIt Campus"
        val body = remoteMessage.notification?.body
            ?: data["body"]
            ?: "You have a new update on FindIt Campus."

        val itemId = data["itemId"]?.takeIf { it.isNotBlank() }
        val claimId = data["claimId"]?.takeIf { it.isNotBlank() }

        showNotification(
            title = title,
            body = body,
            itemId = itemId,
            claimId = claimId,
            messageId = messageId
        )
    }

    private fun showNotification(
        title: String,
        body: String,
        itemId: String?,
        claimId: String?,
        messageId: String?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Log.w(TAG, "Notification skipped: POST_NOTIFICATIONS permission not granted")
                return
            }
        }

        FindItCampusApplication.ensureNotificationChannel(this)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (itemId != null) putExtra(EXTRA_ITEM_ID, itemId)
            if (claimId != null) putExtra(EXTRA_CLAIM_ID, claimId)
        }

        val notificationKey = claimId ?: itemId ?: messageId ?: title
        val notificationId = notificationKey.hashCode()

        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, FindItCampusApplication.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(notificationId, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification permission missing when posting notification", se)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "FindItMessagingService"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_CLAIM_ID = "extra_claim_id"

        private val recentMessageIds = LinkedHashSet<String>()

        @Synchronized
        private fun isDuplicateMessage(messageId: String): Boolean {
            if (recentMessageIds.contains(messageId)) {
                return true
            }
            if (recentMessageIds.size >= 50) {
                val iterator = recentMessageIds.iterator()
                if (iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                }
            }
            recentMessageIds.add(messageId)
            return false
        }
    }
}

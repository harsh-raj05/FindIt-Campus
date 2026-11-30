package com.example.finditcampus

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import com.example.finditcampus.data.repository.RoomItemRepository
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FindItCampusApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appContext = this
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        ensureNotificationChannel(this)

        try {
            RoomItemRepository.getInstance(this)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Sync FCM token on startup when a Firebase user is already authenticated
        appScope.launch {
            try {
                val authRepo = FirebaseAuthRepository.getInstance()
                if (authRepo.currentUser != null) {
                    authRepo.syncFcmToken()
                }
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "findit_notifications"
        const val NOTIFICATION_CHANNEL_NAME = "FindIt Campus Notifications"

        lateinit var appContext: Application
            private set

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        NOTIFICATION_CHANNEL_ID,
                        NOTIFICATION_CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Alerts for lost & found item updates and claim verification requests."
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}

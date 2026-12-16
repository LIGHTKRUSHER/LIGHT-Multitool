package com.example.data.update

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class UpdateFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        subscribeToUpdateTopicIfReady(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val version = data["version"]?.trim()?.removePrefix("v")?.removePrefix("V")
        val releaseUrl = data["release_url"]

        if (!version.isNullOrBlank() &&
            !AppUpdateChecker.isNewerVersion(version, com.example.BuildConfig.VERSION_NAME)
        ) {
            return
        }

        val title = message.notification?.title
            ?: data["title"]
            ?: if (!version.isNullOrBlank()) {
                getString(R.string.update_notif_title, version)
            } else {
                getString(R.string.app_name)
            }

        val body = message.notification?.body
            ?: data["body"]
            ?: getString(R.string.update_notif_body)

        UpdateNotificationHelper.showUpdateNotification(
            context = applicationContext,
            title = title,
            body = body,
            releaseUrl = releaseUrl
        )
    }

    companion object {
        private const val TAG = "UpdateFcmService"
        const val TOPIC_APP_UPDATES = "app_updates"

        fun isFirebaseConfigured(context: Context): Boolean {
            return try {
                FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
            } catch (_: Exception) {
                false
            }
        }

        fun subscribeToUpdateTopicIfReady(context: Context): Boolean {
            if (!isFirebaseConfigured(context)) return false
            return try {
                FirebaseMessaging.getInstance().subscribeToTopic(TOPIC_APP_UPDATES)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}

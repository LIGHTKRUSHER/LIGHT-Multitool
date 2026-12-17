package com.example.data.update

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.BuildConfig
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
        val version = normalizeVersion(data["version"])
        val currentVersion = normalizeVersion(BuildConfig.VERSION_NAME)
        val releaseUrl = data["release_url"]

        if (version.isNotBlank() &&
            !AppUpdateChecker.isNewerVersion(version, currentVersion)
        ) {
            return
        }

        val title = message.notification?.title
            ?: data["title"]
            ?: if (version.isNotBlank()) {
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
        const val UPDATE_PREFS_NAME = "update_topic_prefs"
        const val KEY_TOPIC_SUBSCRIBED = "topic_app_updates_subscribed"

        private fun updatePrefs(context: Context): SharedPreferences {
            return context.applicationContext.getSharedPreferences(
                UPDATE_PREFS_NAME,
                Context.MODE_PRIVATE
            )
        }

        fun normalizeVersion(rawVersion: String?): String {
            return rawVersion.orEmpty().trim().removePrefix("v").removePrefix("V").trim()
        }

        fun isUpdateTopicSubscribed(context: Context): Boolean {
            return updatePrefs(context).getBoolean(KEY_TOPIC_SUBSCRIBED, false)
        }

        private fun setUpdateTopicSubscribed(context: Context, subscribed: Boolean) {
            updatePrefs(context).edit().putBoolean(KEY_TOPIC_SUBSCRIBED, subscribed).apply()
        }

        fun isFirebaseConfigured(context: Context): Boolean {
            return try {
                FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
            } catch (_: Exception) {
                false
            }
        }

        fun subscribeToUpdateTopicIfReady(context: Context): Boolean {
            val appContext = context.applicationContext
            if (!isFirebaseConfigured(appContext)) {
                setUpdateTopicSubscribed(appContext, false)
                return false
            }
            return try {
                FirebaseMessaging.getInstance()
                    .subscribeToTopic(TOPIC_APP_UPDATES)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            setUpdateTopicSubscribed(appContext, true)
                            Log.d(TAG, "Subscribed to topic $TOPIC_APP_UPDATES")
                        } else {
                            setUpdateTopicSubscribed(appContext, false)
                            Log.w(TAG, "Failed to subscribe to topic $TOPIC_APP_UPDATES", task.exception)
                        }
                    }
                isUpdateTopicSubscribed(appContext)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to subscribe to topic $TOPIC_APP_UPDATES", e)
                setUpdateTopicSubscribed(appContext, false)
                false
            }
        }
    }
}

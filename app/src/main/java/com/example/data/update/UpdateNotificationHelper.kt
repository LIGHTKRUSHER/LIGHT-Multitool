package com.example.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object UpdateNotificationHelper {
    const val CHANNEL_ID = "app_updates"
    private const val NOTIFICATION_ID = 7001

    private val VALID_HOST_PATTERN = Regex(
        """([A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)(\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+"""
    )

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.update_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun parseValidHttpsUri(releaseUrl: String?): Uri? {
        val candidate = releaseUrl?.trim().orEmpty()
        if (candidate.isEmpty()) return null
        val uri = try {
            Uri.parse(candidate)
        } catch (_: Exception) {
            return null
        }
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        val host = uri.host?.trim().orEmpty()
        if (host.isEmpty() || host.length > 253 || !VALID_HOST_PATTERN.matches(host)) return null
        return uri
    }

    private fun createMainIntent(context: Context): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }

    private fun createReleaseIntent(context: Context, releaseUrl: String?): Intent? {
        val safeUri = parseValidHttpsUri(releaseUrl) ?: return null
        return try {
            val intent = Intent(Intent.ACTION_VIEW, safeUri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            intent.takeIf { it.resolveActivity(context.packageManager) != null }
        } catch (_: ActivityNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun pendingActivityIntent(context: Context, intent: Intent): PendingIntent? {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return try {
            PendingIntent.getActivity(context, 0, intent, flags)
        } catch (_: ActivityNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun createPendingIntent(context: Context, releaseUrl: String?): PendingIntent? {
        val releaseIntent = createReleaseIntent(context, releaseUrl)
        if (releaseIntent != null) {
            val pending = pendingActivityIntent(context, releaseIntent)
            if (pending != null) return pending
        }
        return pendingActivityIntent(context, createMainIntent(context))
    }

    fun showUpdateNotification(
        context: Context,
        title: String,
        body: String,
        releaseUrl: String? = null
    ) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val pendingIntent = createPendingIntent(context, releaseUrl)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
        }
        val notification = builder.build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }
}

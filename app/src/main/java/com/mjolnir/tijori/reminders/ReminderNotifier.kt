package com.mjolnir.tijori.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mjolnir.tijori.MainActivity
import com.mjolnir.tijori.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Posts the single summary notification. Its content is only a count, never entry details. */
@Singleton
class ReminderNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    fun notifySummary(count: Int) {
        if (count <= 0 || !NotificationPermission.isGranted(context)) return
        ensureChannel()
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(PUBLIC_TITLE)
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(PUBLIC_TITLE)
            .setContentText(summaryText(count))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post: skip silently.
        }
    }

    /** "N folders are waiting for this month's document": a count only, never folder names. */
    fun notifyFolders(count: Int) {
        if (count <= 0 || !NotificationPermission.isGranted(context)) return
        ensureChannel()
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(PUBLIC_TITLE)
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(PUBLIC_TITLE)
            .setContentText(folderText(count))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(FOLDER_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post: skip silently.
        }
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(CHANNEL_ID, PUBLIC_TITLE, NotificationManager.IMPORTANCE_DEFAULT).apply {
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "expiry_reminders"
        private const val NOTIFICATION_ID = 1001
        private const val FOLDER_NOTIFICATION_ID = 1002
        private const val PUBLIC_TITLE = "Document reminders"

        fun folderText(count: Int): String =
            if (count == 1) "1 folder is waiting for this month's document" else "$count folders are waiting for this month's documents"

        fun summaryText(count: Int): String =
            if (count == 1) "1 document needs attention" else "$count documents need attention"
    }
}

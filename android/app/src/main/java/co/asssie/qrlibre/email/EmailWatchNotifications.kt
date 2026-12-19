package co.asssie.qrlibre.email

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.speaker.hasNotificationPermission

/** Channels and notifications of [EmailWatchService]. */
internal object EmailWatchNotifications {
    private const val CHANNEL_ID = "email_watch"
    private const val NOTIFICATION_ID = 42
    private const val ALERT_CHANNEL_ID = "email_watch_alerts"
    private const val ALERT_NOTIFICATION_ID = 43

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL_ID,
                context.getString(R.string.email_watch_alert_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.email_watch_alert_channel_description)
            },
        )
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.email_watch_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.email_watch_channel_description)
                setShowBadge(false)
            }
        manager.createNotificationChannel(channel)
    }

    /**
     * A one-off alert on its own channel: the ongoing notification is silent
     * and disappears with the service, so it cannot carry this message.
     */
    fun notifyProblem(
        context: Context,
        @StringRes title: Int,
        @StringRes text: Int,
    ) {
        if (!hasNotificationPermission(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val body = context.getString(text)
        val notification =
            NotificationCompat
                .Builder(context, ALERT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(context.getString(title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .build()
        manager.notify(ALERT_NOTIFICATION_ID, notification)
    }

    /**
     * The foreground entry every startForegroundService() start owes the
     * system, before any early exit can stop the service. The platform can
     * refuse a foreground start (background limits, or a boot restore on a
     * release newer than the type allows). Stop quietly when it does: the
     * next time the owner opens the app the watch is asked again instead of
     * crashing here.
     */
    fun enterForeground(service: Service): Boolean =
        try {
            ServiceCompat.startForeground(
                service,
                NOTIFICATION_ID,
                buildNotification(service),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                },
            )
            true
        } catch (_: RuntimeException) {
            false
        }

    private fun buildNotification(context: Context): Notification {
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(context.getString(R.string.email_watch_notification_title))
            .setContentText(context.getString(R.string.email_watch_notification_text))
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }
}

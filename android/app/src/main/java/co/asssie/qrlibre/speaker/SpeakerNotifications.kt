package co.asssie.qrlibre.speaker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.DeviceRole

/**
 * Builds and updates the speaker service's fixed notification.
 *
 * The copy stays quiet and never mentions payments or confirmations: it is
 * only the visible handle on the foreground service. Keeping the Android
 * notification details here leaves [SpeakerService] as the lifecycle host.
 */
internal object SpeakerNotifications {
    const val CHANNEL_ID = "speaker_foreground"
    const val NOTIFICATION_ID = 0x51

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.speaker_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.speaker_channel_description)
                setShowBadge(false)
            }
        manager.createNotificationChannel(channel)
    }

    fun strings(context: Context): SpeakerNotificationStrings =
        SpeakerNotificationStrings(
            title = context.getString(R.string.speaker_notification_title),
            connected = context.getString(R.string.speaker_notification_connected),
            searching = context.getString(R.string.speaker_notification_searching),
            announcingLocal = context.getString(R.string.announce_notification_local),
            forwarding = context.getString(R.string.announce_notification_forward),
        )

    fun text(
        role: DeviceRole,
        peerName: String?,
        speakerMode: Boolean,
        connected: Boolean,
        strings: SpeakerNotificationStrings,
    ): String {
        val name =
            if (role == DeviceRole.SPEAKER) {
                if (speakerMode && connected) peerName else null
            } else {
                peerName
            }
        return announceNotificationText(role, name, strings)
    }

    fun build(
        context: Context,
        text: String,
        strings: SpeakerNotificationStrings,
    ): Notification {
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
            .setContentTitle(strings.title)
            .setContentText(text)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }

    fun update(
        context: Context,
        role: DeviceRole,
        peerName: String?,
        speakerMode: Boolean,
        connected: Boolean,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val strings = strings(context)
        val text = text(role, peerName, speakerMode, connected, strings)
        try {
            manager.notify(NOTIFICATION_ID, build(context, text, strings))
        } catch (_: Exception) {
            // A refused notification update never stops the listening.
        }
    }
}

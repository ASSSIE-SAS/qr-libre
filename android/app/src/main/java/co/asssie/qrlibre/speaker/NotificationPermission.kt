package co.asssie.qrlibre.speaker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * The runtime permissions needed to show the fixed speaker notification.
 *
 * `POST_NOTIFICATIONS` is a runtime grant on Android 13+. Below
 * [Build.VERSION_CODES.TIRAMISU] nothing has to be requested, so the list is
 * empty. The permission is not required to listen or speak: the system hides
 * the notification and the foreground service keeps running.
 */
val notificationPermissions: List<String>
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        listOf(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        emptyList()
    }

/** True when the fixed notification can actually be shown to the user. */
fun hasNotificationPermission(context: Context): Boolean {
    val required = notificationPermissions
    if (required.isEmpty()) return true
    return required.all { permission ->
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }
}

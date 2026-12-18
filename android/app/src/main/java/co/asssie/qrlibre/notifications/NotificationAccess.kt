package co.asssie.qrlibre.notifications

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService

object NotificationAccess {

    /**
     * Reads the same system setting the notification-access screen writes.
     * Comparing the package name accepts listener aliases and class renames.
     */
    fun isGranted(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            ENABLED_LISTENERS,
        ) ?: return false
        if (enabled.isBlank()) return false
        return enabled.split(':').any { flat ->
            ComponentName.unflattenFromString(flat)?.packageName == context.packageName
        } || enabled.contains("${context.packageName}/")
    }

    /**
     * Asks the system to rebind the listener. Needed because a force-stop or a
     * device reboot unbinds it while the notification-access setting stays on.
     * Safe to call when access is not granted, and safe to call repeatedly.
     *
     * MIUI ignores `requestRebind` while the listener is stuck unbound, so
     * when the process has no live binding this also toggles the service
     * component off and on with [PackageManager.DONT_KILL_APP]: that makes the
     * system re-run its listener binding without revoking the user's access,
     * the same effect as flipping the switch in Settings by hand. A connected
     * listener is never toggled.
     *
     * @return true when access is granted and the request was made, so the
     * caller can log a fact instead of a no-op.
     */
    fun requestRebind(context: Context): Boolean {
        if (!isGranted(context)) return false
        val component = ComponentName(context, QrLibreNotificationListener::class.java)
        try {
            NotificationListenerService.requestRebind(component)
        } catch (_: RuntimeException) {
            // The system owns the binding; a refusal must not break the screen.
        }
        if (!ListenerConnection.connected.value) {
            toggleListenerComponent(context, component)
        }
        return true
    }

    /**
     * Programmatic equivalent of turning the listener off and on in Settings.
     * The access grant lives in `enabled_notification_listeners`, keyed by
     * component name, so it survives the component toggle.
     */
    private fun toggleListenerComponent(context: Context, component: ComponentName) {
        val manager = context.packageManager
        try {
            manager.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
            manager.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        } catch (_: RuntimeException) {
            // The system owns component state; a refusal must not break the app.
        }
    }

    private const val ENABLED_LISTENERS = "enabled_notification_listeners"
}

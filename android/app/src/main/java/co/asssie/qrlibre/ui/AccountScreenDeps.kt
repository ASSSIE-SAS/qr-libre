package co.asssie.qrlibre.ui

import android.content.Context
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.preferences.AccountTokenStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.ProfileStore
import co.asssie.qrlibre.data.preferences.StoredAccount
import co.asssie.qrlibre.data.sync.AccountSyncStorage
import co.asssie.qrlibre.email.EmailWatchSetting

/** Email cached in Mi cuenta, used to prefill legacy validation screens. */
internal fun accountEmail(context: Context): String = ProfileStore(context.applicationContext).email().orEmpty()

internal class AndroidAccountLocalStore(
    context: Context,
) : AccountLocalStore {
    private val appContext = context.applicationContext
    private val accountStore = AccountTokenStore(appContext)
    private val deviceStore = DeviceTokenStore(appContext)
    private val profileStore = ProfileStore(appContext)

    override fun session(): StoredAccount? = accountStore.load()

    override fun clearSession() = accountStore.clear()

    override fun updateSessionName(name: String) = accountStore.updateDisplayName(name)

    override fun profileName(): String? = profileStore.name()

    override fun profileEmail(): String? = profileStore.email()

    override fun saveProfileEmail(email: String) = profileStore.setEmail(email)

    override fun saveProfileName(name: String) = profileStore.setDisplayName(name)

    override fun clearProfileAccountCache() = profileStore.clearAccountCache()

    override fun clearProfile() = profileStore.clear()

    override fun clearDevice() = deviceStore.clear()

    override fun clearSync() = AccountSyncStorage(appContext).clear()

    override fun stopEmailWatch() = EmailWatchSetting.stop(appContext)

    override fun resetEmailCursor() = EmailWatchSetting.resetCursor(appContext)

    override fun notifyConfigChanged() = ConfigEvents.notifyChanged()
}

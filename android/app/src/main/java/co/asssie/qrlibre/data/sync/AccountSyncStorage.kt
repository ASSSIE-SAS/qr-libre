package co.asssie.qrlibre.data.sync

import android.content.Context
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.preferences.AccountTokenStore
import co.asssie.qrlibre.data.preferences.DayCutoffStore
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.preferences.ProfileStore
import co.asssie.qrlibre.data.preferences.ThemeStore
import co.asssie.qrlibre.domain.AccountPreferences
import co.asssie.qrlibre.domain.LegalGate

/** Whether a photo already on the phone can belong to the account signing in. */
internal enum class AvatarOnSignIn { KEEP, KEEP_PRIVATE, DELETE }

/**
 * A phone keeps the photo after signing out. It must not end up in somebody
 * else's account: another account's photo is deleted, and one of unknown owner
 * stays on the phone without being uploaded.
 */
internal fun avatarOnSignIn(
    previousAccount: String?,
    account: String,
): AvatarOnSignIn =
    when (previousAccount) {
        account -> AvatarOnSignIn.KEEP
        null -> AvatarOnSignIn.KEEP_PRIVATE
        else -> AvatarOnSignIn.DELETE
    }

/** [AccountSyncLocal] over the app's own stores. */
internal class AccountSyncStorage(
    context: Context,
) : AccountSyncLocal {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val profile = ProfileStore(appContext)
    private val account = AccountTokenStore(appContext)
    private val theme = ThemeStore(appContext)
    private val cutoff = DayCutoffStore(appContext)
    private val pairing = PairingStore(appContext)

    override var checked: Boolean
        get() = prefs.getBoolean(KEY_CHECKED, false)
        set(value) = prefs.edit().putBoolean(KEY_CHECKED, value).apply()

    override var syncedAvatar: String?
        get() = prefs.getString(KEY_AVATAR, null)
        set(value) = prefs.edit().putString(KEY_AVATAR, value).apply()

    override var syncedPreferences: String?
        get() = prefs.getString(KEY_PREFERENCES, null)
        set(value) = prefs.edit().putString(KEY_PREFERENCES, value).apply()

    override fun session(): SyncSession? {
        val accepted = LegalGate.canUseDataFeatures(LegalStore(appContext).acceptedVersion())
        val stored = if (accepted) account.load() else null
        // A session from before the sync existed: its photo was picked with it.
        if (stored != null && prefs.getString(KEY_ACCOUNT, null) == null) {
            prefs.edit().putString(KEY_ACCOUNT, stored.accountId).apply()
        }
        return stored?.let { SyncSession(it.accountId, it.token) }
    }

    /** Called with a new session, before its first sync. */
    fun onSignedIn(accountId: String) {
        val previous = prefs.getString(KEY_ACCOUNT, null)
        if (previous == accountId) {
            checked = false
            return
        }
        val privateAvatar =
            when (avatarOnSignIn(previous, accountId)) {
                AvatarOnSignIn.KEEP -> null

                // Marking it as already synced is what keeps it from being uploaded.
                AvatarOnSignIn.KEEP_PRIVATE -> avatar()?.let(::avatarVersion)

                AvatarOnSignIn.DELETE -> {
                    profile.avatarFile().delete()
                    null
                }
            }
        prefs
            .edit()
            .clear()
            .putString(KEY_ACCOUNT, accountId)
            .putString(KEY_AVATAR, privateAvatar)
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    override fun avatar(): ByteArray? {
        val file = profile.avatarFile()
        return runCatching { if (file.isFile) file.readBytes() else null }.getOrNull()
    }

    override fun saveAvatar(image: ByteArray): Boolean = profile.saveAvatar(image)

    override fun preferences(): AccountPreferences =
        AccountPreferences(
            darkTheme = theme.isDark(),
            dayStartHour = cutoff.startHour(),
            dayEndHour = cutoff.endHour(),
            hideBalance = pairing.hideBalance(),
        )

    override fun savePreferences(preferences: AccountPreferences) {
        theme.setDark(preferences.darkTheme)
        cutoff.setSchedule(preferences.dayStartHour, preferences.dayEndHour)
        pairing.setHideBalance(preferences.hideBalance)
    }

    override fun saveName(name: String) {
        if (account.load()?.displayName == name && profile.name() == name) return
        account.updateDisplayName(name)
        profile.setDisplayName(name)
        ConfigEvents.notifyChanged()
    }

    private companion object {
        const val PREFS = "account_sync"
        const val KEY_ACCOUNT = "account_id"
        const val KEY_CHECKED = "checked"
        const val KEY_AVATAR = "synced_avatar"
        const val KEY_PREFERENCES = "synced_preferences"
    }
}

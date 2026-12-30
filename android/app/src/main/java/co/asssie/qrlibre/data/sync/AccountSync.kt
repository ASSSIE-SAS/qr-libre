package co.asssie.qrlibre.data.sync

import co.asssie.qrlibre.data.network.AccountProfileResult
import co.asssie.qrlibre.data.network.AccountSyncState
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.accountSyncState
import co.asssie.qrlibre.data.network.downloadAvatar
import co.asssie.qrlibre.data.network.uploadAvatar
import co.asssie.qrlibre.data.network.uploadPreferences
import co.asssie.qrlibre.domain.AccountPreferences
import co.asssie.qrlibre.domain.SyncAction
import co.asssie.qrlibre.domain.syncAction
import java.security.MessageDigest

/** The session a sync runs for. */
internal data class SyncSession(
    val accountId: String,
    val token: String,
)

/** This phone's side of the sync. */
internal interface AccountSyncLocal {
    /** Null without an account or without the current legal acceptance. */
    fun session(): SyncSession?

    /** Whether the account was already read since the last sign-in. */
    var checked: Boolean
    var syncedAvatar: String?
    var syncedPreferences: String?

    fun avatar(): ByteArray?

    fun saveAvatar(image: ByteArray): Boolean

    fun preferences(): AccountPreferences

    fun savePreferences(preferences: AccountPreferences)

    fun saveName(name: String)
}

internal fun avatarVersion(image: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(image).joinToString("") { "%02x".format(it) }

/**
 * Keeps the name, photo and visual preferences of an account the same on every
 * phone. Bank notices, the paired speaker and the Bre-B key never take part.
 * Best effort and silent: what fails is retried on the next run.
 */
internal class AccountSync(
    private val local: AccountSyncLocal,
    private val client: BackendClient,
) {
    /** Whether something on this phone still has to reach the account. */
    fun hasPendingChanges(): Boolean {
        if (local.session() == null) return false
        val avatar = localAvatarVersion()
        val preferences = localPreferencesKey()
        return !local.checked ||
            (avatar != null && avatar != local.syncedAvatar) ||
            (preferences != null && preferences != local.syncedPreferences)
    }

    /** Runs one sync, off the main thread. Returns true when this phone changed. */
    fun run(): Boolean {
        val session = local.session()
        val remote = session?.let { client.accountSyncState(it.token) }
        return session != null && remote != null && apply(session, remote)
    }

    private fun apply(
        session: SyncSession,
        remote: AccountSyncState,
    ): Boolean {
        syncName(session)
        val avatarChanged = syncAvatar(session, remote.avatarVersion)
        val preferencesChanged = syncPreferences(session, remote.preferences)
        if (isCurrent(session)) local.checked = true
        return avatarChanged || preferencesChanged
    }

    /** The owner may sign out, or into another account, during a request. */
    private fun isCurrent(session: SyncSession): Boolean = local.session() == session

    private fun syncName(session: SyncSession) {
        val profile = (client.accountMe(session.token) as? AccountProfileResult.Success)?.profile
        val name = profile?.displayName ?: return
        if (isCurrent(session)) local.saveName(name)
    }

    private fun localAvatarVersion(): String? = local.avatar()?.let(::avatarVersion)

    /** Defaults nobody chose are not uploaded: they would replace real choices. */
    private fun localPreferencesKey(): String? {
        val preferences = local.preferences()
        val untouched = local.syncedPreferences == null && preferences == AccountPreferences()
        return if (untouched) null else preferences.key()
    }

    private fun syncAvatar(
        session: SyncSession,
        remote: String?,
    ): Boolean {
        val image = local.avatar()
        val version = image?.let(::avatarVersion)
        val action = syncAction(version, local.syncedAvatar, remote)
        if (action == SyncAction.PUSH && image != null) pushAvatar(session, image)
        if (version != null && version == remote) local.syncedAvatar = version
        return action == SyncAction.PULL && pullAvatar(session, version, remote)
    }

    private fun pushAvatar(
        session: SyncSession,
        image: ByteArray,
    ) {
        if (client.uploadAvatar(session.token, image) && isCurrent(session)) {
            local.syncedAvatar = avatarVersion(image)
        }
    }

    private fun pullAvatar(
        session: SyncSession,
        previous: String?,
        remote: String?,
    ): Boolean {
        val image = client.downloadAvatar(session.token)?.takeIf { avatarVersion(it) == remote }
        // A photo picked during the download is newer: the next run uploads it.
        val unchanged = isCurrent(session) && localAvatarVersion() == previous
        val saved = image != null && unchanged && local.saveAvatar(image)
        if (saved) local.syncedAvatar = remote
        return saved
    }

    private fun syncPreferences(
        session: SyncSession,
        remote: AccountPreferences?,
    ): Boolean {
        val key = localPreferencesKey()
        val action = syncAction(key, local.syncedPreferences, remote?.key())
        if (action == SyncAction.PUSH) pushPreferences(session)
        if (key != null && key == remote?.key()) local.syncedPreferences = key
        return action == SyncAction.PULL && remote != null && pullPreferences(session, key, remote)
    }

    private fun pushPreferences(session: SyncSession) {
        val current = local.preferences()
        if (client.uploadPreferences(session.token, current) && isCurrent(session)) {
            local.syncedPreferences = current.key()
        }
    }

    private fun pullPreferences(
        session: SyncSession,
        previous: String?,
        remote: AccountPreferences,
    ): Boolean {
        val unchanged = isCurrent(session) && localPreferencesKey() == previous
        if (unchanged) {
            local.syncedPreferences = remote.key()
            local.savePreferences(remote)
        }
        return unchanged
    }
}

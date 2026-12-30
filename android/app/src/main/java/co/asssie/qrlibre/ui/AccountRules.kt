package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.network.AccountActionResult
import co.asssie.qrlibre.data.network.AccountProfile
import co.asssie.qrlibre.data.network.AccountProfileResult
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.confirmAccountDeletion
import co.asssie.qrlibre.data.network.requestAccountDeletion
import co.asssie.qrlibre.data.preferences.AccountTokenStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.ProfileStore
import co.asssie.qrlibre.data.sync.AccountSyncStorage
import co.asssie.qrlibre.email.EmailWatchSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Mi cuenta only becomes editable once a real account session exists. */
internal fun accountCanEdit(hasAccount: Boolean): Boolean = hasAccount

/** Cached account name for headers; blank strings fall back to the default. */
internal fun accountHeaderName(cached: String?): String? = cached?.trim()?.takeIf { it.isNotEmpty() }

/** Legacy phones keep using the validation email as local profile; accounts do not. */
internal fun shouldRememberLegacyValidationEmail(hasAccount: Boolean): Boolean = !hasAccount

/** Keeps only the six digits of an account OTP field while typing. */
internal fun sanitizeRegistrationCode(value: String): String = value.filter { it in '0'..'9' }.take(6)

/** The business email linked to the account, if the profile has one. */
internal fun accountValidationEmail(profile: AccountProfile?): String? =
    profile
        ?.merchant
        ?.email
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

/** True when the typed name differs from the last saved name and is not blank. */
internal fun accountNameDirty(
    current: String,
    saved: String,
): Boolean = current.isNotBlank() && current.trim() != saved.trim()

/** Whether the profile has a linked merchant email that can be unlinked. */
internal fun accountHasLinkedMerchant(profile: AccountProfile?): Boolean = accountValidationEmail(profile) != null

/** An unauthorized profile response drops back to the locked Mi cuenta state. */
internal fun accountLockedAfter(result: AccountProfileResult): Boolean = result == AccountProfileResult.Unauthorized

/** A successful unlink clears the local device pairing and its history. */
internal fun accountUnlinkClearsDevice(result: AccountActionResult): Boolean = result == AccountActionResult.Done

/** An unauthorized unlink drops the account session back to the locked state. */
internal fun accountUnlinkLocksSession(result: AccountActionResult) = result == AccountActionResult.Unauthorized

/** Session, profile cache and actions of the Mi cuenta screen. */
internal class AccountScreenState(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val accountStore = AccountTokenStore(appContext)
    private val deviceStore = DeviceTokenStore(appContext)
    val profileStore = ProfileStore(appContext)
    private val client = BackendClient(signer = DeviceAttestation(appContext))

    var session by mutableStateOf(accountStore.load())
    var sessionExpired by mutableStateOf(false)
    var profile by mutableStateOf<AccountProfile?>(null)
    var error by mutableStateOf<AccountProfileResult?>(null)
    var unlinkError by mutableStateOf(false)
    private val initialName =
        session?.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: profileStore.name().orEmpty()
    var name by mutableStateOf(initialName)
    private var savedName by mutableStateOf(initialName)
    var accountEmail by mutableStateOf(session?.email.orEmpty())
    var avatarKey by mutableStateOf(0)
    var busy by mutableStateOf(false)
    var saved by mutableStateOf(false)

    val deletion =
        AccountDeletionState(
            scope = scope,
            calls =
                AccountDeletionCalls(
                    requestCode = { client.requestAccountDeletion(session?.token.orEmpty()) },
                    confirm = { code -> client.confirmAccountDeletion(session?.token.orEmpty(), code) },
                ),
            onDeleted = ::forgetDeletedAccount,
            onUnauthorized = { clearSession(expired = true) },
        )

    fun updateName(value: String) {
        name = value.take(PROFILE_NAME_MAX_CHARS)
        saved = false
        error = null
    }

    fun canSaveName(): Boolean = session != null && !busy && accountNameDirty(name, savedName)

    fun onAvatarPicked() {
        avatarKey += 1
        saved = false
        ConfigEvents.notifyChanged()
    }

    suspend fun loadProfile() {
        val current = session ?: return
        error = null
        val result = withContext(Dispatchers.IO) { client.accountMe(current.token) }
        when (result) {
            is AccountProfileResult.Success -> applyProfile(result.profile)
            AccountProfileResult.Unauthorized -> clearSession(expired = true)
            AccountProfileResult.Conflict,
            AccountProfileResult.Unavailable,
            -> error = result
            AccountProfileResult.UpgradeRequired -> error = result
        }
    }

    fun saveName() {
        val current = session ?: return
        if (busy || !canSaveName()) return
        val clean = name.trim()
        busy = true
        saved = false
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { client.updateAccountName(current.token, clean) }
            busy = false
            when (result) {
                is AccountProfileResult.Success -> {
                    applyProfile(result.profile)
                    saved = true
                }
                AccountProfileResult.Unauthorized -> clearSession(expired = true)
                AccountProfileResult.Conflict,
                AccountProfileResult.Unavailable,
                -> error = result
                AccountProfileResult.UpgradeRequired -> error = result
            }
        }
    }

    fun unlinkMerchant() {
        val current = session ?: return
        if (busy) return
        busy = true
        unlinkError = false
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { client.unlinkMerchant(current.token) }
            busy = false
            when {
                accountUnlinkClearsDevice(result) -> {
                    EmailWatchSetting.stop(appContext)
                    EmailWatchSetting.resetCursor(appContext)
                    withContext(Dispatchers.IO) { deviceStore.clear() }
                    profile = profile?.copy(merchant = null)
                    loadProfile()
                }
                accountUnlinkLocksSession(result) -> clearSession(expired = true)
                else -> unlinkError = true
            }
        }
    }

    fun logout() {
        val current = session ?: return
        if (busy) return
        busy = true
        error = null
        scope.launch {
            withContext(Dispatchers.IO) { client.logoutAccount(current.token) }
            busy = false
            clearSession(expired = false)
        }
    }

    /** The server erased the account: drop its session, profile, avatar and pairing. */
    private suspend fun forgetDeletedAccount() {
        if (accountHasLinkedMerchant(profile)) {
            EmailWatchSetting.stop(appContext)
            EmailWatchSetting.resetCursor(appContext)
            withContext(Dispatchers.IO) { deviceStore.clear() }
        }
        clearSession(expired = false)
        profileStore.clear()
        AccountSyncStorage(appContext).clear()
        name = ""
        savedName = ""
        accountEmail = ""
        avatarKey += 1
    }

    private fun applyProfile(loaded: AccountProfile) {
        profile = loaded
        accountEmail = loaded.email
        profileStore.setEmail(loaded.email)
        val cleanName = loaded.displayName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName != null) {
            name = cleanName
            savedName = cleanName
            accountStore.updateDisplayName(cleanName)
            profileStore.setDisplayName(cleanName)
        }
    }

    private fun clearSession(expired: Boolean) {
        accountStore.clear()
        profileStore.clearAccountCache()
        profile = null
        session = null
        sessionExpired = expired
        error = null
        unlinkError = false
        saved = false
    }
}

package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.asssie.qrlibre.data.account.AccountGateway
import co.asssie.qrlibre.data.account.BackendAccountGateway
import co.asssie.qrlibre.data.network.AccountProfile
import co.asssie.qrlibre.data.network.AccountProfileResult
import co.asssie.qrlibre.data.preferences.StoredAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Local data Mi cuenta reads and edits; replaceable in tests. */
internal interface AccountLocalStore {
    fun session(): StoredAccount?

    fun clearSession()

    fun updateSessionName(name: String)

    fun profileName(): String?

    fun profileEmail(): String?

    fun saveProfileEmail(email: String)

    fun saveProfileName(name: String)

    fun clearProfileAccountCache()

    fun clearProfile()

    fun clearDevice()

    fun clearSync()

    fun stopEmailWatch()

    fun resetEmailCursor()

    fun notifyConfigChanged()
}

/** Session, profile, name dialog and photo state of Mi cuenta. */
internal class AccountScreenState(
    private val scope: CoroutineScope,
    private val local: AccountLocalStore,
    private val gateway: AccountGateway,
) {
    constructor(context: Context, scope: CoroutineScope) : this(
        scope,
        AndroidAccountLocalStore(context),
        BackendAccountGateway(context),
    )

    var session by mutableStateOf(local.session())
    var sessionExpired by mutableStateOf(false)
    var profile by mutableStateOf<AccountProfile?>(null)
    var profileLoading by mutableStateOf(false)
    var profileError by mutableStateOf<AccountProfileResult?>(null)
    var unlinkError by mutableStateOf(false)
    private val initialName =
        session?.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: local.profileName().orEmpty()
    var name by mutableStateOf(initialName)
    var savedName by mutableStateOf(initialName)
    var nameDraft by mutableStateOf(initialName)
    var editingName by mutableStateOf(false)
    var nameSaving by mutableStateOf(false)
    var nameError by mutableStateOf<AccountProfileResult?>(null)
    var saved by mutableStateOf(false)
    var accountEmail by mutableStateOf(session?.email.orEmpty())
    var avatarKey by mutableStateOf(0)
    var avatarSaving by mutableStateOf(false)
    var avatarError by mutableStateOf(false)
    var busy by mutableStateOf(false)

    val deletion =
        AccountDeletionState(
            scope = scope,
            calls =
                AccountDeletionCalls(
                    requestCode = { gateway.requestDeletion(session?.token.orEmpty()) },
                    confirm = { code -> gateway.confirmDeletion(session?.token.orEmpty(), code) },
                ),
            onDeleted = ::forgetDeletedAccount,
            onUnauthorized = { clearSession(expired = true) },
        )

    fun openNameEditor() {
        if (busy) return
        nameDraft = name
        nameError = null
        saved = false
        editingName = true
    }

    fun updateNameDraft(value: String) {
        if (nameSaving) return
        nameDraft = value.take(PROFILE_NAME_MAX_CHARS)
        nameError = null
    }

    fun cancelNameEditing() {
        if (nameSaving) return
        editingName = false
        nameError = null
        name = savedName
        nameDraft = name
    }

    fun canSaveName(): Boolean = !busy && !nameSaving && accountNameDirty(nameDraft, savedName)

    fun saveName() {
        val current = session ?: return
        if (!canSaveName()) return
        val clean = nameDraft.trim()
        busy = true
        nameSaving = true
        nameError = null
        saved = false
        scope.launch {
            val result = withContext(Dispatchers.IO) { gateway.updateAccountName(current.token, clean) }
            busy = false
            nameSaving = false
            when (result) {
                is AccountProfileResult.Success -> {
                    editingName = false
                    applyProfile(result.profile)
                    saved = true
                    nameDraft = name
                }
                AccountProfileResult.Unauthorized -> clearSession(expired = true)
                AccountProfileResult.Conflict,
                AccountProfileResult.Unavailable,
                AccountProfileResult.UpgradeRequired,
                -> nameError = result
            }
        }
    }

    suspend fun loadProfile() {
        val current = session ?: return
        profileLoading = true
        profileError = null
        val result = withContext(Dispatchers.IO) { gateway.accountMe(current.token) }
        profileLoading = false
        when (result) {
            is AccountProfileResult.Success -> applyProfile(result.profile)
            AccountProfileResult.Unauthorized -> clearSession(expired = true)
            AccountProfileResult.Conflict,
            AccountProfileResult.Unavailable,
            AccountProfileResult.UpgradeRequired,
            -> profileError = result
        }
    }

    /** Retry after a failed profile load. */
    fun retryLoadProfile() {
        if (profileLoading) return
        scope.launch { loadProfile() }
    }

    fun beginAvatarSave() {
        if (avatarSaving) return
        avatarSaving = true
        avatarError = false
    }

    fun finishAvatarSave(ok: Boolean) {
        avatarSaving = false
        avatarError = !ok
        if (ok) {
            avatarKey += 1
            saved = false
            local.notifyConfigChanged()
        }
    }

    fun reportAvatarError() {
        avatarSaving = false
        avatarError = true
    }

    fun unlinkMerchant() {
        val current = session ?: return
        if (busy) return
        busy = true
        unlinkError = false
        profileError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { gateway.unlinkMerchant(current.token) }
            busy = false
            when {
                accountUnlinkClearsDevice(result) -> {
                    local.stopEmailWatch()
                    local.resetEmailCursor()
                    withContext(Dispatchers.IO) { local.clearDevice() }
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
        profileError = null
        scope.launch {
            withContext(Dispatchers.IO) { gateway.logoutAccount(current.token) }
            busy = false
            clearSession(expired = false)
        }
    }

    /** The server erased the account: drop its session, profile, avatar and pairing. */
    private suspend fun forgetDeletedAccount() {
        if (accountHasLinkedMerchant(profile)) {
            local.stopEmailWatch()
            local.resetEmailCursor()
            withContext(Dispatchers.IO) { local.clearDevice() }
        }
        clearSession(expired = false)
        local.clearProfile()
        local.clearSync()
        avatarKey += 1
    }

    private fun applyProfile(loaded: AccountProfile) {
        profile = loaded
        accountEmail = loaded.email
        local.saveProfileEmail(loaded.email)
        val cleanName = loaded.displayName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName != null) {
            savedName = cleanName
            local.updateSessionName(cleanName)
            local.saveProfileName(cleanName)
            if (!editingName) {
                name = cleanName
                nameDraft = cleanName
            }
        }
    }

    private fun clearSession(expired: Boolean) {
        local.clearSession()
        local.clearProfileAccountCache()
        profile = null
        session = null
        sessionExpired = expired
        profileLoading = false
        profileError = null
        unlinkError = false
        busy = false
        nameSaving = false
        editingName = false
        nameError = null
        saved = false
        name = ""
        savedName = ""
        nameDraft = ""
        accountEmail = ""
        avatarSaving = false
        avatarError = false
    }
}

package co.asssie.qrlibre.domain

private const val FULL_DAY_HOUR = 0

/** The visual preferences that follow an account to every phone. */
data class AccountPreferences(
    val darkTheme: Boolean = false,
    val dayStartHour: Int = FULL_DAY_HOUR,
    val dayEndHour: Int = FULL_DAY_HOUR,
    val hideBalance: Boolean = false,
) {
    /** Stable text to tell whether two copies are the same. */
    fun key(): String = "$darkTheme|$dayStartHour|$dayEndHour|$hideBalance"
}

enum class SyncAction { NONE, PUSH, PULL }

/**
 * What to do with one value that lives on this phone and in the account.
 * Each argument identifies a copy: [local] on this phone, [remote] in the
 * account and [synced] the one both had last time; null means there is none.
 *
 * A change made here is uploaded and one made on another phone is downloaded.
 * When the phone never synced with the account, the account wins.
 */
fun syncAction(
    local: String?,
    synced: String?,
    remote: String?,
): SyncAction =
    when {
        local == remote -> SyncAction.NONE
        remote == null -> if (local == synced) SyncAction.NONE else SyncAction.PUSH
        local == null || synced == null || local == synced -> SyncAction.PULL
        else -> SyncAction.PUSH
    }

package co.asssie.qrlibre.data.preferences
import android.content.Context
import android.content.SharedPreferences
import co.asssie.qrlibre.pairing.PairingPayload
import co.asssie.qrlibre.pairing.randomPairingSecret
import java.util.Base64
import java.util.UUID
import co.asssie.qrlibre.data.persistence.KeystoreSecrets
import co.asssie.qrlibre.domain.FrameCounter
import co.asssie.qrlibre.domain.breBKey
import co.asssie.qrlibre.domain.decodeBreBCode
import co.asssie.qrlibre.domain.encodeBreBCode

/** What this phone does in a capture/speaker pair. */
enum class DeviceRole {
    CAPTURE,
    SPEAKER,
}

/**
 * The other phone in the pair, as carried by the pairing QR.
 *
 * [secretBase64Url] is the HMAC key, base64url without padding. It is kept
 * encoded everywhere outside the crypto code and must never be logged.
 */
data class PairedPeer(
    val name: String,
    val secretBase64Url: String,
    val serviceUuid: String,
    /** Public BLE address recorded on the first connection, when available. */
    val address: String? = null,
)

/**
 * Persisted pairing state: the role this phone plays, the single stored peer,
 * and the emitter identity shown in the QR.
 *
 * Preferences are private to the app and the HMAC secret is sealed with an
 * AES-256-GCM Keystore key when written; backups are off.
 */
class PairingStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val displayStore = DisplayBondStore(
        object : DisplayPreferences {
            override fun read(key: String): String? = prefs.getString(key, null)

            override fun write(key: String, value: String?) {
                val editor = prefs.edit()
                if (value == null) editor.remove(key) else editor.putString(key, value)
                editor.apply()
            }
        },
    )

    /** Defaults to [DeviceRole.CAPTURE] so a fresh install keeps capturing as today. */
    fun role(): DeviceRole =
        when (prefs.getString(KEY_ROLE, null)) {
            DeviceRole.SPEAKER.name -> DeviceRole.SPEAKER
            // Anything unreadable falls back to the role the app already ships.
            else -> DeviceRole.CAPTURE
        }

    /**
     * Persists [role]. A real role change also clears the peer: a pairing is
     * bound to the direction it was made for, so a stored speaker must not
     * become the peer of a phone that now sounds.
     */
    fun setRole(role: DeviceRole) {
        val changed = role() != role
        val editor = prefs.edit().putString(KEY_ROLE, role.name)
        if (changed) removePeer(editor)
        editor.apply()
    }

    /**
     * The next framing counter for this capture phone. Persisted so a process
     * restart does not reuse a value and let an old frame look fresh.
     */
    @Synchronized
    fun nextFrameCounter(): Long {
        val next = FrameCounter.next(prefs.getLong(KEY_FRAME_COUNTER, 0L))
        // commit(), not apply(): the value must be durable before the frame is
        // sent, otherwise a crash could reuse it and re-open a replay window.
        check(prefs.edit().putLong(KEY_FRAME_COUNTER, next).commit()) {
            "frame counter not persisted"
        }
        return next
    }

    /**
     * Accepts [counter] once. The speaker persists the last value it accepted
     * and rejects anything that is not strictly greater, which blocks replays
     * of a captured frame.
     */
    @Synchronized
    fun acceptFrameCounter(counter: Long): Boolean {
        val last = prefs.getLong(KEY_LAST_FRAME_COUNTER, 0L)
        if (!FrameCounter.accepts(last, counter)) return false
        // Persist before exposing the frame; a failed write fails closed.
        return prefs.edit().putLong(KEY_LAST_FRAME_COUNTER, counter).commit()
    }

    /** The stored peer, or null when unpaired or when the stored data is unusable. */
    fun peer(): PairedPeer? {
        val name = prefs.getString(KEY_PEER_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val secret = readSecret(KEY_PEER_SECRET)
            ?.takeIf { decodesToSecret(it) }
            ?: return null
        val uuid = prefs.getString(KEY_PEER_UUID, null)
            ?.takeIf(::isUuid)
            ?: return null
        return PairedPeer(
            name = name,
            secretBase64Url = secret,
            serviceUuid = uuid,
            address = prefs.getString(KEY_PEER_ADDRESS, null)?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Whether an unpaired capture phone reads its own notices out loud.
     * Defaults to true, so a fresh install announces without visiting settings.
     */
    fun announceLocal(): Boolean =
        decodeAnnounceLocal(prefs.getString(KEY_ANNOUNCE_LOCAL, null))

    /** Persists [enabled] for the local announcer. */
    fun setAnnounceLocal(enabled: Boolean) {
        prefs.edit()
            .putString(KEY_ANNOUNCE_LOCAL, encodeAnnounceLocal(enabled))
            .apply()
    }

    /**
     * Whether the history lists every stored notice. Defaults to false: only
     * incoming payments are shown, while outgoing and marketing rows stay
     * stored for the learning corpus and the export.
     */
    fun showAllNotices(): Boolean =
        decodeShowAllNotices(prefs.getString(KEY_SHOW_ALL_NOTICES, null))

    /** Persists [enabled] for the history filter. No row is ever deleted. */
    fun setShowAllNotices(enabled: Boolean) {
        prefs.edit()
            .putString(KEY_SHOW_ALL_NOTICES, encodeShowAllNotices(enabled))
            .apply()
    }

    /**
     * Whether the Inicio hero masks the day's total. Defaults to false: the
     * amount is shown until the owner chooses to hide it.
     */
    fun hideBalance(): Boolean =
        decodeHideBalance(prefs.getString(KEY_HIDE_BALANCE, null))

    /** Persists [hidden] for the hero's amount. */
    fun setHideBalance(hidden: Boolean) {
        prefs.edit()
            .putString(KEY_HIDE_BALANCE, encodeHideBalance(hidden))
            .apply()
    }

    /**
     * The owner's Bre-B QR payload, or null when nothing usable is stored.
     * It belongs in this store because it is a per-install preference, but it
     * is independent of the role and the peer.
     */
    fun breBCode(): String? = decodeBreBCode(prefs.getString(KEY_BREB_CODE, null))

    /**
     * Stores [raw] verbatim after trimming the edges. Returns false and writes
     * nothing when the payload is blank or outside the accepted length.
     */
    fun saveBreBCode(raw: String?): Boolean {
        val code = encodeBreBCode(raw) ?: return false
        val editor = prefs.edit().putString(KEY_BREB_CODE, code)
        if (prefs.getString(KEY_BREB_CODE, null) != code) {
            editor.putLong(KEY_BREB_CHANGED_AT, System.currentTimeMillis())
        }
        editor.apply()
        return true
    }

    /** When the stored Bre-B payload last changed, or null when never stored. */
    fun breBCodeChangedAt(): Long? =
        prefs.getLong(KEY_BREB_CHANGED_AT, 0L).takeIf { it > 0 }

    /**
     * Forgets the stored Bre-B payload without touching pairing or settings.
     *
     * Deleting also records the change date. Without it, deleting and then
     * scanning a new code would look like a first save and skip the device
     * check; the date is only written when a code was actually removed, so a
     * merchant that never had a QR can still save the first one freely.
     */
    fun clearBreBCode() {
        val editor = prefs.edit().remove(KEY_BREB_CODE)
        if (prefs.getString(KEY_BREB_CODE, null) != null) {
            editor.putLong(KEY_BREB_CHANGED_AT, System.currentTimeMillis())
        }
        editor.apply()
    }

    /**
     * Forgets the emitter identity so the next capture use mints a new QR and a
     * new frame key. Called when the owner unpairs: a QR photographed during
     * the pairing window must not keep authorising a new peer afterwards.
     *
     * Returns false when the new state could not be persisted; the caller keeps
     * the old QR instead of showing one that will not survive a restart.
     */
    @Synchronized
    fun rotateLocalPayload(): Boolean =
        prefs.edit()
            .remove(KEY_LOCAL_NAME)
            .remove(KEY_LOCAL_SECRET)
            .remove(KEY_LOCAL_UUID)
            .remove(KEY_FRAME_COUNTER)
            .remove(KEY_LAST_FRAME_COUNTER)
            .commit()

    /**
     * The Bre-B key implied by the stored payload, or null when no payload is
     * stored or it carries no recognisable key.
     *
     * It is derived on read from what the owner already imported; there is no
     * separate field to type or keep in sync with the payload.
     */
    fun breBKeyText(): String? = breBCode()?.let(::breBKey)

    /**
     * The BLE address of the provisioned external display, or null when no
     * display is paired or the bond predates the address being stored.
     *
     * The address is the display's identity: every board advertises the same
     * "QR Libre" name, so only the address tells a display from the speaker on
     * the GATT server.
     */
    fun displayAddress(): String? = displayStore.bond()?.address

    /** The human label the display advertised, or null when no display is paired. */
    fun displayLabel(): String? = displayStore.bond()?.label

    /**
     * The provisioned external display as the owner saw it. Kept for the
     * screens; [displayAddress] is the identity used on the link.
     */
    fun displayId(): String? = displayLabel()

    /**
     * Remembers the display that accepted the provisioning write, keeping its
     * address and its label apart. A blank address is ignored because it can
     * never match a connection.
     */
    fun saveDisplay(address: String, label: String) {
        displayStore.save(address = address, label = label)
    }

    /** Forgets the external display without touching the speaker peer. */
    fun clearDisplay() {
        displayStore.clear()
    }

    /**
     * Observes every persisted pairing change. The speaker service uses it to
     * re-decide its mode when the role, peer or local setting changes without
     * an explicit service reconcile, such as a speaker that connects for the
     * first time while the capture screen is open.
     */
    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    /** Stops observing; safe even if [listener] was never registered. */
    fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    /** Stores [peer], replacing any previous one. There is only ever one. */
    fun savePeer(peer: PairedPeer) {
        val sealedSecret = KeystoreSecrets.seal(peer.secretBase64Url) ?: peer.secretBase64Url
        prefs.edit()
            .putString(KEY_PEER_NAME, peer.name)
            .putString(KEY_PEER_SECRET, sealedSecret)
            .putString(KEY_PEER_UUID, peer.serviceUuid)
            .putString(KEY_PEER_ADDRESS, peer.address)
            // A new peer starts with no accepted frame; the old counter belongs
            // to the previous link and must not reject the first fresh frame.
            .remove(KEY_LAST_FRAME_COUNTER)
            .apply()
    }

    /** Forgets the peer without touching the role. */
    fun clearPeer() {
        removePeer(prefs.edit()).apply()
    }

    /**
     * The emitter identity this phone shows in its QR, or null before it has
     * ever been created. The secret is only minted for the capture role.
     */
    fun localPayload(): PairingPayload? {
        val name = prefs.getString(KEY_LOCAL_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val secret = readSecret(KEY_LOCAL_SECRET)
            ?.takeIf { decodesToSecret(it) }
            ?.let(::decodeSecret)
            ?: return null
        val uuid = prefs.getString(KEY_LOCAL_UUID, null)
            ?.takeIf(::isUuid)
            ?: return null
        return PairingPayload(deviceName = name, secret = secret, serviceUuid = uuid)
    }

    /**
     * Returns the persisted emitter identity, creating it once on first use.
     *
     * The secret and the service UUID are minted here exactly once; later calls
     * and app restarts return the same bytes, so the QR does not change while
     * the role stays [DeviceRole.CAPTURE].
     */
    fun localPayloadOrCreate(deviceName: String): PairingPayload {
        localPayload()?.let { return it }

        val payload = PairingPayload(
            deviceName = deviceName.ifBlank { FALLBACK_DEVICE_NAME }.take(MAX_DEVICE_NAME),
            secret = randomPairingSecret(),
            serviceUuid = UUID.randomUUID().toString(),
        )
        val encodedSecret = encodeSecret(payload.secret)
        prefs.edit()
            .putString(KEY_LOCAL_NAME, payload.deviceName)
            .putString(KEY_LOCAL_SECRET, KeystoreSecrets.seal(encodedSecret) ?: encodedSecret)
            .putString(KEY_LOCAL_UUID, payload.serviceUuid)
            // A new secret starts a new frame sequence. The previous counters
            // belong to a key that no receiver should accept again.
            .remove(KEY_FRAME_COUNTER)
            .remove(KEY_LAST_FRAME_COUNTER)
            .apply()
        return payload
    }

    /**
     * Reads a secret that may be sealed by [KeystoreSecrets]. A legacy plaintext
     * value is migrated in place (best effort) and still returned, so an upgrade
     * never unpairs a phone.
     */
    private fun readSecret(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        if (!KeystoreSecrets.isSealed(stored)) {
            KeystoreSecrets.seal(stored)?.let { prefs.edit().putString(key, it).apply() }
            return stored
        }
        return KeystoreSecrets.open(stored)
    }

    private fun removePeer(
        editor: android.content.SharedPreferences.Editor,
    ): android.content.SharedPreferences.Editor =
        editor
            .remove(KEY_PEER_NAME)
            .remove(KEY_PEER_SECRET)
            .remove(KEY_PEER_UUID)
            .remove(KEY_PEER_ADDRESS)
            .remove(KEY_FRAME_COUNTER)
            .remove(KEY_LAST_FRAME_COUNTER)

    private companion object {
        const val PREFS_NAME = "qr_libre_pairing"
        const val KEY_ROLE = "role"
        const val KEY_PEER_NAME = "peer_name"
        const val KEY_PEER_SECRET = "peer_secret"
        const val KEY_PEER_UUID = "peer_uuid"
        const val KEY_PEER_ADDRESS = "peer_address"
        const val KEY_LOCAL_NAME = "local_name"
        const val KEY_LOCAL_SECRET = "local_secret"
        const val KEY_LOCAL_UUID = "local_uuid"
        const val KEY_ANNOUNCE_LOCAL = "announce_local"
        const val KEY_SHOW_ALL_NOTICES = "show_all_notices"
        const val KEY_HIDE_BALANCE = "hide_balance"
        const val KEY_BREB_CODE = "breb_code"
        const val KEY_BREB_CHANGED_AT = "breb_changed_at"
        const val KEY_FRAME_COUNTER = "frame_counter"
        const val KEY_LAST_FRAME_COUNTER = "last_frame_counter"

        const val SECRET_BYTES = 16
        const val MAX_DEVICE_NAME = 64
        const val FALLBACK_DEVICE_NAME = "QR Libre"
    }
}

private fun encodeSecret(secret: ByteArray): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(secret)

private fun decodeSecret(text: String): ByteArray? =
    try {
        Base64.getUrlDecoder().decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }

private fun decodesToSecret(text: String): Boolean = decodeSecret(text)?.size == 16

private fun isUuid(text: String): Boolean =
    try {
        UUID.fromString(text)
        true
    } catch (_: IllegalArgumentException) {
        false
    }

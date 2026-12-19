package co.asssie.qrlibre.speaker

import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.PairedPeer
import co.asssie.qrlibre.domain.SpeechStrings
import co.asssie.qrlibre.pairing.CaptureFrame
import co.asssie.qrlibre.pairing.speakerAnnouncement

/** Which voice modes the stored pairing asks the service to run. */
data class SpeakerModes(
    val speaker: Boolean,
    val local: Boolean,
)

/**
 * Pure decisions of speaker mode: which modes should run, which received
 * frames are new, and what sentence a frame earns.
 *
 * No Android imports here, so the rules are exercised on the JVM. The service
 * remains the host that applies the modes and owns coroutines and the store.
 */
internal class SpeakerSession {
    private var spokenKey: String? = null

    /** Re-reads the stored inputs and says which mode should be on. */
    fun modes(
        role: DeviceRole,
        peer: PairedPeer?,
        announceLocal: Boolean,
        displayBonded: Boolean,
    ): SpeakerModes =
        SpeakerModes(
            speaker = shouldRunSpeakerService(role, peer),
            local = shouldAnnounceLocally(role, peer, announceLocal, displayBonded),
        )

    /** Whether the foreground service still has voice work in the stored state. */
    fun voiceRuns(
        role: DeviceRole,
        peer: PairedPeer?,
        announceLocal: Boolean,
        displayBonded: Boolean,
    ): Boolean = shouldRunVoiceService(role, peer, announceLocal, displayBonded)

    /** Seeds the dedupe key with the last message already shown before start. */
    fun seedLastFrame(frame: CaptureFrame?) {
        spokenKey = frame?.let(::frameKey)
    }

    /** Returns true once per frame key; a replay of the same frame is dropped. */
    fun acceptFrame(frame: CaptureFrame): Boolean {
        val key = frameKey(frame)
        if (key == spokenKey) return false
        spokenKey = key
        return true
    }

    companion object {
        private fun frameKey(frame: CaptureFrame): String = "${frame.id}:${frame.epochMs}:${frame.counter}"

        /** The sentence a frame earns, or null when it stays silent. */
        fun announcementText(
            frame: CaptureFrame,
            strings: SpeechStrings,
        ): String? = speakerAnnouncement(frame, strings).text
    }
}

package co.asssie.qrlibre.speaker

/**
 * Shape and timing of the cue that opens a recognised payment: one short
 * acknowledgment tone and one short double-beat vibration, with the voice a
 * beat later.
 *
 * The tone comes from the platform's own tone table, so no audio asset or new
 * dependency ships. These constants are the whole timing contract the service
 * follows; [SPEECH_DELAY_MS] is longer than [TONE_MS] so the voice never talks
 * over the chime.
 */
object LocalCue {

    /** One acknowledgment beep: long enough to hear, short enough not to delay. */
    const val TONE_MS = 300

    /** Tone player volume, 0..100. The stream volume still scales the result. */
    const val VOLUME = 90

    /** Wait before the voice, so it follows the tone instead of overlapping it. */
    const val SPEECH_DELAY_MS = 400L

    /**
     * Waveform timings in milliseconds: wait 0, buzz 120, rest 80, buzz 120.
     * The platform reads them as alternating off/on starting with off, and the
     * whole cue is 320 ms, so two notices cannot stack into a long rumble.
     */
    val VIBRATION_MS = longArrayOf(0, 120, 80, 120)
}

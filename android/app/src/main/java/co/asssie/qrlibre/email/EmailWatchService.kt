package co.asssie.qrlibre.email

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.ServiceCompat
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.attest.ensureDeviceAttestation
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.domain.EmailObservation
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.health.AppHealthReporter
import co.asssie.qrlibre.pairing.CaptureMessage
import co.asssie.qrlibre.push.PushRegistration
import co.asssie.qrlibre.speaker.AnnouncementGate
import co.asssie.qrlibre.speaker.applyVoiceLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Announces the payments that already reached the backend by email, with the
 * same voice the app uses for local notifications. It polls the read-only
 * observations endpoint while it runs, so it needs no notification-listener
 * access: this is the engine for the email-only build.
 *
 * The service is started only from Settings when the phone is paired. On its
 * first start it resumes after the last sequence already synced, so a payment
 * read from the validation screen is not replayed. Nothing is uploaded.
 */
private const val BACKFILL_LIMIT = 200

/** A push woke the watch: the message is empty, so poll right away (#65). */
internal const val EMAIL_WATCH_ACTION_PUSH = "co.asssie.qrlibre.action.PUSH_POLL"

class EmailWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Conflated: several pushes before the poll runs mean one extra poll. */
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null
    private var tts: TextToSpeech? = null

    /** Sentences polled before the engine finished starting. */
    private val speechQueue = PendingSpeechQueue()
    private var lastSpoken = 0L

    /** True until the first page after a fresh pairing is drained without speaking. */
    private var priming = false

    /** The pairing [lastSpoken] and [priming] belong to. */
    private var watchOwner: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    /** The engine reports its status from its own thread, possibly before [tts] is set. */
    private var ttsStatus = TextToSpeech.ERROR

    override fun onCreate() {
        super.onCreate()
        // A killed process can leave an outage behind; this run starts clean.
        EmailWatchSetting(this).offlineSince = null
        EmailWatchNotifications.createChannel(this)
        // The engine may call the listener back before the assignment below
        // finishes. Keeping the status and retrying from both places makes the
        // speech queue ready in either order; 0.8.10 lost the callback in that
        // race and never spoke again.
        tts =
            TextToSpeech(this) { status ->
                ttsStatus = status
                markSpeechReady()
            }
        markSpeechReady()
    }

    /** Marks the queue ready once, as soon as the engine reported success. */
    private fun markSpeechReady() {
        if (ttsStatus != TextToSpeech.SUCCESS) return
        val engine = tts ?: return
        // The voice follows the language chosen in the app, not the phone's,
        // the same way the notification path does.
        applyVoiceLanguage(engine, resources.configuration.locales[0])
        speechQueue.markReady { item ->
            engine.speak(item.text, TextToSpeech.QUEUE_ADD, null, item.id)
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // Every startForegroundService() start must end in startForeground(),
        // even one that decides to stop right away: 0.8.13 crashed when a
        // push arrived while the watch was off, the early exits ran first
        // and the system killed the app for the unfulfilled contract. Enter
        // the foreground first, then decide whether to stay; a foreground
        // service that stops immediately removes its own notification.
        if (!EmailWatchNotifications.enterForeground(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val setting = EmailWatchSetting(this)
        val store = DeviceTokenStore(this)
        val device = store.load()
        if (!setting.enabled || device == null) {
            // Still linked, but the Keystore did not answer (it happens right
            // after a reboot): say so instead of stopping unseen.
            if (setting.enabled && store.hasToken()) {
                notifyProblem(
                    R.string.email_watch_boot_paused_title,
                    R.string.email_watch_boot_paused_text,
                )
            }
            stopSelf()
            return START_NOT_STICKY
        }
        if (!canStartEmailWatch(LegalStore(this).acceptedVersion())) {
            notifyProblem(
                R.string.email_watch_legal_title,
                R.string.email_watch_legal_text,
            )
            stopSelf()
            return START_NOT_STICKY
        }
        // With a paired phone, ask Firebase for a push token; without Play
        // Services this is a no-op and the poll keeps working (#65).
        PushRegistration.ensureRegistered(this)
        if (intent?.action == EMAIL_WATCH_ACTION_PUSH) wake.trySend(Unit)
        backfillHistory()
        // The watch cursor only counts for the pairing it was written with; a
        // new device token starts from zero. A fresh pairing has no cursor at
        // all: the first page is backend history, not something that just
        // arrived, so it is neither spoken nor written as today's credit.
        // A push or the app coming to the front starts the service again: the
        // running watch keeps its place, and only another pairing moves it.
        val owner = cursorOwner(device.deviceId, device.merchantId)
        if (owner != watchOwner) {
            val resume =
                watchResume(
                    watchSeq = setting.bindCursor(owner),
                    syncSeq = store.lastSeq(),
                    primed = setting.primed,
                )
            lastSpoken = resume.cursor
            priming = resume.priming
            watchOwner = owner
        }
        if (job == null) {
            job =
                scope.launch {
                    val client =
                        BackendClient(
                            signer = DeviceAttestation(this@EmailWatchService),
                        )
                    val db = EmailObservationsDb.get(this@EmailWatchService)
                    val radar = RadarStore(this@EmailWatchService)
                    val health = EmailWatchHealth(System.currentTimeMillis())
                    while (isActive) {
                        val current = store.load()
                        if (current == null && setting.enabled && store.hasToken()) {
                            // The Keystore can fail for a moment; the pairing
                            // is still there, so try again instead of stopping.
                            reportFailure(health)
                            delay(retryIntervalMillis(POLL_BATTERY_MS, health.failures))
                            continue
                        }
                        if (current == null || !EmailWatchSetting(this@EmailWatchService).enabled) {
                            stopSelf()
                            break
                        }
                        runCatching {
                            ensureDeviceAttestation(
                                this@EmailWatchService,
                                client,
                                current.deviceId,
                                current.token,
                            )
                        }
                        val legalStore = LegalStore(this@EmailWatchService)
                        if (!canStartEmailWatch(legalStore.acceptedVersion())) {
                            notifyProblem(
                                R.string.email_watch_legal_title,
                                R.string.email_watch_legal_text,
                            )
                            stopSelf()
                            break
                        }
                        // Throttled inside: a change right away, else once a day (#16).
                        AppHealthReporter.syncBlocking(this@EmailWatchService, client)
                        if (legalStore.syncedVersion() < LegalGate.LEGAL_VERSION) {
                            val consent =
                                client.recordConsent(
                                    current.token,
                                    LegalGate.LEGAL_VERSION,
                                )
                            if (consent == ConsentResult.Recorded) {
                                legalStore.markSynced(LegalGate.LEGAL_VERSION)
                            }
                        }
                        var rateLimitWait: Long? = null
                        when (val result = client.observations(current.token, lastSpoken)) {
                            is ObservationsResult.Success -> {
                                reportSuccess(health)
                                val observations = result.observations.sortedBy { it.seq }
                                if (priming) {
                                    // Drain every old page before announcing: an
                                    // empty page ends priming, a non-empty one only
                                    // moves the cursor forward.
                                    val newest = primedCursor(lastSpoken, observations.map { it.seq })
                                    if (newest != null) {
                                        lastSpoken = newest
                                        EmailWatchSetting(this@EmailWatchService).lastSeq = newest
                                    } else {
                                        priming = false
                                        // Remembered, or the next start would take
                                        // the first real payment for old history.
                                        setting.primed = true
                                    }
                                } else {
                                    var late = 0
                                    observations.forEach { observation ->
                                        if (observation.seq <= lastSpoken) return@forEach
                                        db.upsert(listOf(observation))
                                        radar.recordEmailObservations(listOf(observation))
                                        lastSpoken = observation.seq
                                        EmailWatchSetting(this@EmailWatchService).lastSeq = lastSpoken
                                        if (isCreditObservation(observation)) recordInHistory(observation)
                                        if (!shouldAnnounceEmailObservation(observation)) return@forEach
                                        if (isLateObservation(observation.occurredAt, System.currentTimeMillis())) {
                                            late++
                                        } else {
                                            announce(observation)
                                        }
                                    }
                                    announceLate(late)
                                }
                            }

                            ObservationsResult.Unauthorized -> {
                                // The device was revoked: retrying can never work,
                                // so forget the token and turn the watch off instead
                                // of dying again on every boot.
                                unpair(db)
                                break
                            }

                            ObservationsResult.UpgradeRequired -> {
                                // The preference stays on: once the app is updated
                                // and opened, the watch resumes by itself.
                                notifyProblem(
                                    R.string.update_title,
                                    R.string.email_watch_upgrade_text,
                                )
                                stopSelf()
                                break
                            }

                            is ObservationsResult.RateLimited -> {
                                reportFailure(health)
                                rateLimitWait = rateLimitWaitMillis(result.retryAfterSeconds)
                            }

                            ObservationsResult.Unavailable -> reportFailure(health)
                        }
                        if (rateLimitWait != null) {
                            // A push does not shorten this wait: asking earlier is
                            // what keeps the limit full for every phone behind
                            // the same address.
                            delay(rateLimitWait)
                            continue
                        }
                        // A plugged counter phone polls fast; on battery it backs
                        // off so the watch does not drain the phone.
                        val charging =
                            getSystemService(BatteryManager::class.java)
                                ?.isCharging == true
                        // A push only says "there is something new": wake early
                        // instead of waiting for the next interval (#65).
                        val wait = retryIntervalMillis(pollIntervalMillis(charging), health.failures)
                        withTimeoutOrNull(wait) { wake.receive() }
                    }
                }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        job = null
        scope.cancel()
        speechQueue.reset()
        tts?.stop()
        tts?.shutdown()
        tts = null
        EmailWatchSetting(this).offlineSince = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    /** The server answered: clears a reported outage and says it is over. */
    private fun reportSuccess(health: EmailWatchHealth) {
        if (health.onSuccess(System.currentTimeMillis()) != LinkChange.RECOVERED) return
        EmailWatchNotifications.showLink(this, null)
        speakStatus("email-link-on", getString(R.string.email_watch_recovered_speech))
    }

    /** One more look without an answer: tells the owner once it is an outage. */
    private fun reportFailure(health: EmailWatchHealth) {
        if (health.onFailure(System.currentTimeMillis()) != LinkChange.LOST) return
        EmailWatchNotifications.showLink(this, health.offlineSince)
        speakStatus("email-link-off", getString(R.string.email_watch_offline_speech))
    }

    /**
     * Payments from while the phone was cut off: saying each one would sound
     * like money arriving right now, so they are counted in one sentence.
     */
    private fun announceLate(count: Int) {
        if (count == 0) return
        speakStatus(
            "email-late-$lastSpoken",
            resources.getQuantityString(R.plurals.email_watch_late_speech, count, count),
        )
    }

    /** Speaks about the watch itself, only where a payment would be spoken. */
    private fun speakStatus(
        id: String,
        text: String,
    ) {
        if (speaksCreditsHere(this)) say(PendingUtterance(id, text))
    }

    /**
     * Mirrors the payment into the local history so the Home and History tabs
     * show the same credit the voice announces. An unverified observation is
     * stored as unverified, so it is labelled for manual checking and never
     * counts toward the verified daily total.
     */
    private fun recordInHistory(observation: EmailObservation) {
        if (!isCreditObservation(observation)) return
        // The Home and History tabs read the captures database; without this
        // event a payment mirrored here only shows up after reopening the app.
        if (mirrorEmailObservationsToHistory(this, listOf(observation))) {
            CaptureEvents.notifyChanged()
        }
    }

    /**
     * Mirrors the observations the backend already stored but the history
     * never received, idempotently, and lets rows an older version mirrored as
     * verified follow the server's status from now on.
     */
    private fun backfillHistory() {
        val observations = EmailObservationsDb.get(this).recent(BACKFILL_LIMIT)
        mirrorEmailObservationsToHistory(this, observations)
        if (correctEmailHistory(this) > 0) CaptureEvents.notifyChanged()
    }

    /**
     * Announces [observation] where the pairing says it belongs: the paired
     * speaker first, and this phone only when it could not deliver.
     * The same payment already announced from its notification stays silent.
     */
    private fun announce(observation: EmailObservation) {
        if (!isCreditObservation(observation)) return
        val now = System.currentTimeMillis()
        if (!AnnouncementGate.shouldAnnounce(observation.amountMinor, AnnouncementGate.Source.EMAIL, now)) {
            // The same payment was already announced from its notification.
            return
        }
        val message =
            emailCaptureMessage(
                observation,
                epochMs = observationEpochMillis(observation.occurredAt, now),
            )
        val pairing = PairingStore(this)
        val role = pairing.role()
        val delivered = if (shouldForwardCredit(role)) forwardToAccessory(message) else false
        if (shouldSpeakCreditHere(
                role = role,
                peer = pairing.peer(),
                enabled = pairing.announceLocal(),
                delivered = delivered,
            )
        ) {
            speakLocally(observation)
        }
    }

    /**
     * Sends one email payment over the same encrypted link the captured
     * notifications use. A Bluetooth failure or an absent speaker returns false
     * so the local voice covers it.
     */
    private fun forwardToAccessory(message: CaptureMessage): Boolean =
        try {
            CaptureBroadcaster.get(this).onCaptured(message)
        } catch (error: Exception) {
            Log.d(TAG, "Bluetooth send skipped: ${error.javaClass.simpleName}")
            false
        }

    /**
     * Speaks [observation] here, or keeps it until the engine is ready: the
     * cursor already moved past it, so dropping it here would lose the voice
     * for that payment for good.
     */
    private fun speakLocally(observation: EmailObservation) {
        val pesos = observation.amountMinor / 100
        // The sentence is built here from the amount alone: no text the
        // server sends, not even the bank name, is ever read aloud.
        val text = getString(R.string.email_watch_speech, pesos)
        say(PendingUtterance("email-${observation.seq}", text))
    }

    private fun say(utterance: PendingUtterance) {
        speechQueue.enqueueOrRun(utterance) { item ->
            tts?.speak(item.text, TextToSpeech.QUEUE_ADD, null, item.id)
        }
    }

    private fun unpair(db: EmailObservationsDb) {
        DeviceTokenStore(this).clear()
        db.clear()
        notifyProblem(
            R.string.email_watch_unpaired_title,
            R.string.email_watch_unpaired_text,
        )
        // Turns the preference off and stops this service.
        EmailWatchSetting.stop(this)
    }

    private fun notifyProblem(
        @StringRes title: Int,
        @StringRes text: Int,
    ) {
        EmailWatchNotifications.notifyProblem(this, title, text)
    }

    private companion object {
        const val TAG = "QrLibreEmailWatch"
    }
}

/** Whether this phone is the one that would speak a payment aloud. */
private fun speaksCreditsHere(context: Context): Boolean {
    val pairing = PairingStore(context)
    return shouldSpeakCreditHere(
        role = pairing.role(),
        peer = pairing.peer(),
        enabled = pairing.announceLocal(),
        delivered = false,
    )
}

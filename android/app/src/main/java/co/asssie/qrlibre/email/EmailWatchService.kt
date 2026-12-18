package co.asssie.qrlibre.email

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.attest.ensureDeviceAttestation
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.network.ConsentResult
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.persistence.RadarStore
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.pairing.CaptureMessage
import co.asssie.qrlibre.push.PushRegistration
import co.asssie.qrlibre.data.network.ObservationsResult
import co.asssie.qrlibre.speaker.AnnouncementGate
import co.asssie.qrlibre.speaker.applyVoiceLanguage
import co.asssie.qrlibre.speaker.hasNotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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


    override fun onBind(intent: Intent?): IBinder? = null

    /** The engine reports its status from its own thread, possibly before [tts] is set. */
    private var ttsStatus = TextToSpeech.ERROR

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // The engine may call the listener back before the assignment below
        // finishes. Keeping the status and retrying from both places makes the
        // speech queue ready in either order; 0.8.10 lost the callback in that
        // race and never spoke again.
        tts = TextToSpeech(this) { status ->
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Every startForegroundService() start must end in startForeground(),
        // even one that decides to stop right away: 0.8.13 crashed when a
        // push arrived while the watch was off, the early exits ran first
        // and the system killed the app for the unfulfilled contract. Enter
        // the foreground first, then decide whether to stay; a foreground
        // service that stops immediately removes its own notification.
        if (!enterForeground()) return START_NOT_STICKY
        val setting = EmailWatchSetting(this)
        val store = DeviceTokenStore(this)
        val device = store.load()
        if (!setting.enabled || device == null) {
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
        val resume = watchResume(
            watchSeq = setting.bindCursor(cursorOwner(device.deviceId, device.merchantId)),
            syncSeq = store.lastSeq(),
        )
        lastSpoken = resume.cursor
        priming = resume.priming
        if (job == null) {
            job = scope.launch {
                val client = BackendClient(
                    signer = DeviceAttestation(this@EmailWatchService),
                )
                val db = EmailObservationsDb.get(this@EmailWatchService)
                val radar = RadarStore(this@EmailWatchService)
                while (isActive) {
                    val current = store.load()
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
                    if (legalStore.syncedVersion() < LegalGate.LEGAL_VERSION) {
                        val consent = client.recordConsent(
                            current.token,
                            LegalGate.LEGAL_VERSION,
                        )
                        if (consent == ConsentResult.Recorded) {
                            legalStore.markSynced(LegalGate.LEGAL_VERSION)
                        }
                    }
                    when (val result = client.observations(current.token, lastSpoken)) {
                        is ObservationsResult.Success -> {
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
                                }
                            } else {
                                observations.forEach { observation ->
                                    if (observation.seq <= lastSpoken) return@forEach
                                    db.upsert(listOf(observation))
                                    radar.recordEmailObservations(listOf(observation))
                                    lastSpoken = observation.seq
                                    EmailWatchSetting(this@EmailWatchService).lastSeq = lastSpoken
                                    if (isCreditObservation(observation)) recordInHistory(observation)
                                    if (shouldAnnounceEmailObservation(observation)) announce(observation)
                                }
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

                        ObservationsResult.Unavailable -> Unit
                    }
                    // A plugged counter phone polls fast; on battery it backs
                    // off so the watch does not drain the phone.
                    val charging = getSystemService(BatteryManager::class.java)
                        ?.isCharging == true
                    // A push only says "there is something new": wake early
                    // instead of waiting for the next interval (#65).
                    withTimeoutOrNull(pollIntervalMillis(charging)) { wake.receive() }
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
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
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
     * speaker or display first, and this phone only when it could not deliver.
     * The same payment already announced from its notification stays silent.
     */
    private fun announce(observation: EmailObservation) {
        if (!isCreditObservation(observation)) return
        val now = System.currentTimeMillis()
        if (!AnnouncementGate.shouldAnnounce(observation.amountMinor, AnnouncementGate.Source.EMAIL, now)) {
            // The same payment was already announced from its notification.
            return
        }
        val message = emailCaptureMessage(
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
                displayBonded = pairing.displayAddress() != null,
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
        speechQueue.enqueueOrRun(PendingUtterance("email-${observation.seq}", text)) { item ->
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

    /**
     * A one-off alert on its own channel: the ongoing notification is silent
     * and disappears with the service, so it cannot carry this message.
     */
    private fun notifyProblem(@StringRes title: Int, @StringRes text: Int) {
        if (!hasNotificationPermission(this)) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = getString(text)
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(getString(title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        manager.notify(ALERT_NOTIFICATION_ID, notification)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL_ID,
                getString(R.string.email_watch_alert_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = getString(R.string.email_watch_alert_channel_description)
            },
        )
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.email_watch_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.email_watch_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * The foreground entry every startForegroundService() start owes the
     * system, before any early exit can stop the service. The platform can
     * refuse a foreground start (background limits, or a boot restore on a
     * release newer than the type allows). Stop quietly when it does: the
     * next time the owner opens the app the watch is asked again instead of
     * crashing here.
     */
    private fun enterForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            },
        )
        true
    } catch (_: RuntimeException) {
        stopSelf()
        false
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(getString(R.string.email_watch_notification_title))
            .setContentText(getString(R.string.email_watch_notification_text))
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }

    private companion object {
        const val TAG = "QrLibreEmailWatch"
        const val CHANNEL_ID = "email_watch"
        const val NOTIFICATION_ID = 42
        const val ALERT_CHANNEL_ID = "email_watch_alerts"
        const val ALERT_NOTIFICATION_ID = 43
    }
}

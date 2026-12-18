package co.asssie.qrlibre.email

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.sqlite.SQLiteException
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.network.ConsentResult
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
import co.asssie.qrlibre.speaker.SpokenVoice
import co.asssie.qrlibre.speaker.hasNotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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

/** Sentences kept while the voice is starting. */
private const val SPEECH_BACKLOG = 50

/** A push woke the watch: the message is empty, so poll right away (#65). */
internal const val EMAIL_WATCH_ACTION_PUSH = "co.asssie.qrlibre.action.PUSH_POLL"

class EmailWatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Conflated: several pushes before the poll runs mean one extra poll. */
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null

    /** The pairing [job] reads for; a new pairing gets a new job. */
    private var jobOwner: String? = null

    private var voice: SpokenVoice? = null

    /**
     * Sentences waiting for the voice, in arrival order. The cursor has already
     * moved past them, so they wait for a slow engine instead of being dropped;
     * the bound only matters when the voice never comes up.
     */
    private val speech = Channel<String>(SPEECH_BACKLOG, BufferOverflow.DROP_OLDEST)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val player = SpokenVoice(this)
        voice = player
        scope.launch {
            for (sentence in speech) player.speak(sentence)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // First of all: the system kills the app when a service asked to run in
        // the foreground stops before showing its notification, whatever the
        // reason to stop is.
        if (!enterForeground()) {
            notifyProblem(
                R.string.email_watch_boot_paused_title,
                R.string.email_watch_boot_paused_text,
            )
            stopSelf()
            return START_NOT_STICKY
        }
        val setting = EmailWatchSetting(this)
        val store = DeviceTokenStore(this)
        val device = store.load()
        if (!setting.enabled || device == null) {
            if (setting.enabled && store.hasToken()) {
                // Still linked, but the Keystore did not answer (it happens
                // right after a reboot). Say so instead of stopping unseen.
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
        if (intent?.action == EMAIL_WATCH_ACTION_PUSH) {
            wake.trySend(Unit)
        } else {
            // With a paired phone, ask Firebase for a push token; without Play
            // Services this is a no-op and the poll keeps working (#65).
            PushRegistration.ensureRegistered(this)
            scope.launch { backfillHistory() }
        }
        val owner = cursorOwner(device.deviceId, device.merchantId)
        // A push or the app coming to the front starts the service again. The
        // running job keeps its own cursor; only another pairing replaces it.
        if (job?.isActive != true || jobOwner != owner) {
            job?.cancel()
            jobOwner = owner
            job = scope.launch { watch(setting, store, owner) }
        }
        return START_STICKY
    }

    /** False when the system refuses the foreground start. */
    private fun enterForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(EmailWatchStatus.offlineSince.value),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            },
        )
        true
    } catch (_: RuntimeException) {
        // Background limits, or a boot restore on a release newer than the
        // type allows (Android 15). The caller tells the owner.
        false
    }

    /** Polls for one pairing until it is cancelled or the watch must stop. */
    private suspend fun CoroutineScope.watch(
        setting: EmailWatchSetting,
        store: DeviceTokenStore,
        owner: String,
    ) {
        // The watch cursor only counts for the pairing it was written with; a
        // new device token starts from zero. A fresh pairing has no cursor at
        // all: the first pages are backend history, not something that just
        // arrived, so they are neither spoken nor written as today's credit.
        val resume = watchResume(
            watchSeq = setting.bindCursor(owner),
            syncSeq = store.lastSeq(),
            primed = setting.primed,
        )
        var cursor = resume.cursor
        var priming = resume.priming
        if (!priming) setting.primed = true
        val client = BackendClient()
        val db = EmailObservationsDb.get(this@EmailWatchService)
        val health = EmailWatchHealth(System.currentTimeMillis())
        showLink(null)

        while (isActive) {
            val current = store.load()
            if (current == null && store.hasToken() && setting.enabled) {
                // The Keystore can fail for a moment; the pairing is still there.
                reportFailure(health)
                delay(retryIntervalMillis(POLL_BATTERY_MS, health.failures))
                continue
            }
            if (current == null || !setting.enabled) {
                stopSelf()
                return
            }
            // Linked again while this job ran: its cursor means nothing for the
            // new pairing, and the start that follows brings the right job.
            if (cursorOwner(current.deviceId, current.merchantId) != owner) return
            val legalStore = LegalStore(this@EmailWatchService)
            if (!canStartEmailWatch(legalStore.acceptedVersion())) {
                notifyProblem(
                    R.string.email_watch_legal_title,
                    R.string.email_watch_legal_text,
                )
                stopSelf()
                return
            }
            if (legalStore.syncedVersion() < LegalGate.LEGAL_VERSION) {
                val consent = client.recordConsent(current.token, LegalGate.LEGAL_VERSION)
                if (consent == ConsentResult.Recorded) {
                    legalStore.markSynced(LegalGate.LEGAL_VERSION)
                }
            }
            val result = client.observations(current.token, cursor)
            // The request cannot be cancelled. If another pairing replaced this
            // job meanwhile, its answer must not touch the new one.
            if (!isActive) return
            var rateLimitWait: Long? = null
            when (result) {
                is ObservationsResult.Success -> {
                    if (health.onSuccess(System.currentTimeMillis()) == LinkChange.RECOVERED) {
                        showLink(null)
                        speech.trySend(getString(R.string.email_watch_recovered_speech))
                    }
                    val observations = result.observations.sortedBy { it.seq }
                    if (priming) {
                        // Drain every old page before announcing: an empty page
                        // ends priming, a non-empty one only moves the cursor.
                        val newest = primedCursor(cursor, observations.map { it.seq })
                        if (newest != null) {
                            cursor = newest
                            setting.lastSeq = newest
                        } else {
                            priming = false
                            // Remembered, or the next start of the service would
                            // take the first real payment for old history.
                            setting.primed = true
                        }
                    } else {
                        cursor = announce(db, setting, observations, cursor)
                    }
                }

                ObservationsResult.Unauthorized -> {
                    // The device was revoked: retrying can never work, so
                    // forget the token and turn the watch off instead of dying
                    // again on every boot.
                    unpair(db)
                    return
                }

                ObservationsResult.UpgradeRequired -> {
                    // The preference stays on: once the app is updated and
                    // opened, the watch resumes by itself.
                    notifyProblem(
                        R.string.update_title,
                        R.string.email_watch_upgrade_text,
                    )
                    voice?.speak(getString(R.string.email_watch_stopped_speech))
                    stopSelf()
                    return
                }

                is ObservationsResult.RateLimited -> {
                    reportFailure(health)
                    rateLimitWait = rateLimitWaitMillis(result.retryAfterSeconds)
                }

                ObservationsResult.Unavailable -> reportFailure(health)
            }
            if (rateLimitWait != null) {
                // A push does not shorten this wait: asking earlier is what
                // keeps the limit full for every phone behind the same address.
                delay(rateLimitWait)
                continue
            }
            // A plugged counter phone polls fast; on battery it backs off so
            // the watch does not drain the phone.
            val charging = getSystemService(BatteryManager::class.java)?.isCharging == true
            val wait = retryIntervalMillis(pollIntervalMillis(charging), health.failures)
            // A push only says "there is something new": wake early instead of
            // waiting for the next interval (#65).
            withTimeoutOrNull(wait) { wake.receive() }
        }
    }

    /** Stores and speaks one page of new observations; returns the new cursor. */
    private fun announce(
        db: EmailObservationsDb,
        setting: EmailWatchSetting,
        observations: List<EmailObservation>,
        from: Long,
    ): Long {
        var cursor = from
        var late = 0
        val radar = RadarStore(this)
        observations.forEach { observation ->
            if (observation.seq <= cursor) return@forEach
            try {
                db.upsert(listOf(observation))
                radar.recordEmailObservations(listOf(observation))
                recordInHistory(observation)
            } catch (_: SQLiteException) {
                // A full disk must not close the app: the payment is still
                // spoken, which is what the counter needs right now.
            }
            cursor = observation.seq
            setting.lastSeq = cursor
            if (!emailObservationHandling(observation).announce) return@forEach
            if (isLateObservation(observation.occurredAt, System.currentTimeMillis())) {
                late++
            } else {
                route(observation)
            }
        }
        if (late > 0) {
            // Payments from while the phone was cut off: saying each one would
            // sound like money arriving right now.
            speech.trySend(
                resources.getQuantityString(R.plurals.email_watch_late_speech, late, late),
            )
        }
        return cursor
    }

    private fun reportFailure(health: EmailWatchHealth) {
        if (health.onFailure(System.currentTimeMillis()) != LinkChange.LOST) return
        showLink(health.offlineSince)
        speech.trySend(getString(R.string.email_watch_offline_speech))
    }

    /** Shows the state of the link in the fixed notification and the screens. */
    private fun showLink(offlineSince: Long?) {
        if (EmailWatchStatus.offlineSince.value == offlineSince) return
        EmailWatchStatus.publish(offlineSince)
        if (!hasNotificationPermission(this)) return
        getSystemService(NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID, buildNotification(offlineSince))
    }

    override fun onDestroy() {
        job?.cancel()
        job = null
        scope.cancel()
        speech.close()
        voice?.close()
        voice = null
        EmailWatchStatus.publish(null)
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
    private fun route(observation: EmailObservation) {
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
        val delivered = if (shouldForwardEmail(role)) forwardToAccessory(message) else false
        if (shouldSpeakEmailHere(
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

    /** Queues [observation] for this phone's voice. */
    private fun speakLocally(observation: EmailObservation) {
        val pesos = observation.amountMinor / 100
        // The sentence is built here from the amount alone: no text the
        // server sends, not even the bank name, is ever read aloud.
        speech.trySend(getString(R.string.email_watch_speech, pesos))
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

    private fun buildNotification(offlineSince: Long?): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(getString(R.string.email_watch_notification_title))
            .setContentText(
                if (offlineSince == null) {
                    getString(R.string.email_watch_notification_text)
                } else {
                    getString(R.string.email_watch_offline_since, clockTime(this, offlineSince))
                },
            )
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

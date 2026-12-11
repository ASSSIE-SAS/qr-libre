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
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import co.asssie.qrlibre.MainActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.BackendClient
import co.asssie.qrlibre.data.CaptureEvents
import co.asssie.qrlibre.data.CaptureSource
import co.asssie.qrlibre.data.CapturesDb
import co.asssie.qrlibre.data.ConsentResult
import co.asssie.qrlibre.data.DeviceTokenStore
import co.asssie.qrlibre.data.EmailObservation
import co.asssie.qrlibre.data.EmailObservationsDb
import co.asssie.qrlibre.data.LegalGate
import co.asssie.qrlibre.data.LegalStore
import co.asssie.qrlibre.data.ObservationsResult
import co.asssie.qrlibre.speaker.AnnouncementGate
import co.asssie.qrlibre.speaker.hasNotificationPermission
import co.asssie.qrlibre.ui.formatCop
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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

class EmailWatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lastSpoken = 0L

    /** True until the first page after a fresh pairing is drained without speaking. */
    private var priming = false


    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale.getDefault())
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
        try {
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
        } catch (_: RuntimeException) {
            // The platform can refuse a foreground start (background limits, or
            // a boot restore on a release newer than the type allows). Stop
            // quietly: the next time the owner opens the app the watch is
            // asked again instead of crashing here.
            stopSelf()
            return START_NOT_STICKY
        }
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
                val client = BackendClient()
                val db = EmailObservationsDb.get(this@EmailWatchService)
                while (isActive) {
                    val current = store.load()
                    if (current == null || !EmailWatchSetting(this@EmailWatchService).enabled) {
                        stopSelf()
                        break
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
                                    lastSpoken = observation.seq
                                    EmailWatchSetting(this@EmailWatchService).lastSeq = lastSpoken
                                    val handling = emailObservationHandling(observation)
                                    recordInHistory(observation, handling.recordAsVerified)
                                    if (handling.announce) speak(observation)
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
                    delay(pollIntervalMillis(charging))
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        job = null
        scope.cancel()
        tts?.stop()
        tts?.shutdown()
        tts = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }


    /**
     * Mirrors the payment into the local history so the Home and History tabs
     * show the same credit the voice announces. Every bank goes through
     * [emailHistoryRow]; Nequi keeps its push shape and the rest use the
     * synthetic mirror package, so the row is classified as a credit either way.
     * An unverified observation is stored as unverified, so it is labelled for
     * manual checking and never counts toward the verified daily total.
     */
    private fun recordInHistory(observation: EmailObservation, verified: Boolean) {
        val row = emailHistoryRow(observation)
        val epochMs = occurredAtMillis(observation)
        val db = CapturesDb.get(this)
        // Re-running this path — a restarted service, a reset cursor — must not
        // leave the same payment in the list twice. The observation sequence,
        // not the time, is what identifies it.
        if (db.hasObservation(observation.seq)) return
        // A row written by 0.8.4 has no identity; adopt it instead of adding a
        // second copy of the same payment.
        if (db.adoptExactObservation(row.packageName, row.title, row.body, epochMs, observation.seq)) {
            return
        }
        db.insertCapture(
            packageName = row.packageName,
            app = row.app,
            title = row.title,
            body = row.body,
            epochMs = epochMs,
            source = CaptureSource.EMAIL,
            verified = verified,
            observationSeq = observation.seq,
        )
        CaptureEvents.notifyChanged()
    }

    /**
     * Mirrors the observations the backend already stored but the history
     * never received. Before this version only Nequi reached the list, so a
     * phone that heard other banks has payments in the validation list and
     * nothing in Home or History. [CapturesDb.hasObservation] keeps it idempotent.
     * An unverified observation is mirrored as unverified, never as money.
     */
    private fun backfillHistory() {
        val observations = EmailObservationsDb.get(this).recent(BACKFILL_LIMIT)
        var changed = false
        observations.forEach { observation ->
            val row = emailHistoryRow(observation)
            val epochMs = occurredAtMillis(observation)
            val db = CapturesDb.get(this)
            if (db.hasObservation(observation.seq)) return@forEach
            if (db.adoptExactObservation(row.packageName, row.title, row.body, epochMs, observation.seq)) {
                return@forEach
            }
            db.insertCapture(
                packageName = row.packageName,
                app = row.app,
                title = row.title,
                body = row.body,
                epochMs = epochMs,
                source = CaptureSource.EMAIL,
                // Same rule as a live observation: only a verified one counts.
                verified = emailObservationHandling(observation).recordAsVerified,
                observationSeq = observation.seq,
            )
            changed = true
        }
        // Rows an older version mirrored as verified follow the server's
        // status from now on.
        if (correctEmailHistory(this) > 0) changed = true
        if (changed) CaptureEvents.notifyChanged()
    }

    /**
     * The payment's own time when the backend sent one, so a mirrored row
     * keeps the day it happened instead of pretending it is today.
     */
    private fun occurredAtMillis(observation: EmailObservation): Long =
        observationEpochMillis(observation.occurredAt, System.currentTimeMillis())

    private fun speak(observation: EmailObservation) {
        if (!ttsReady) return
        if (!AnnouncementGate.shouldAnnounce(observation.amountMinor, AnnouncementGate.Source.EMAIL, System.currentTimeMillis())) {
            // The same payment was already announced from its notification.
            return
        }
        val pesos = observation.amountMinor / 100
        val text = getString(R.string.email_watch_speech, observation.provider, pesos)
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "email-${observation.seq}")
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
        const val CHANNEL_ID = "email_watch"
        const val NOTIFICATION_ID = 42
        const val ALERT_CHANNEL_ID = "email_watch_alerts"
        const val ALERT_NOTIFICATION_ID = 43
    }
}

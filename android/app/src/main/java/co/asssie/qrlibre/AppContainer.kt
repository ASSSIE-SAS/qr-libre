package co.asssie.qrlibre

import android.app.Application
import android.content.Context
import co.asssie.qrlibre.bluetooth.CaptureBroadcaster
import co.asssie.qrlibre.bluetooth.CaptureReceiver
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.persistence.EmailObservationsDb

/**
 * Composition root (#193, #290): the one place that builds the process-wide
 * databases and Bluetooth links. Each is created on first use and lives as
 * long as the process, as the static `get(context)` accessors did before.
 *
 * Screens and ViewModels receive what they need from here; Android
 * components (services, receivers) that the system creates reach it through
 * [appContainer].
 */
internal class AppContainer(
    private val app: Application,
) {
    val captures: CapturesDb by lazy { CapturesDb(app) }
    val emailObservations: EmailObservationsDb by lazy { EmailObservationsDb(app) }
    val captureBroadcaster: CaptureBroadcaster by lazy { CaptureBroadcaster(app) }
    val captureReceiver: CaptureReceiver by lazy { CaptureReceiver(app) }
}

/** The process's [AppContainer], from any context of this app. */
internal val Context.appContainer: AppContainer
    get() = (applicationContext as QrLibreApplication).container

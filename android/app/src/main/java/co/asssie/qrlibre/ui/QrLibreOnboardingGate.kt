package co.asssie.qrlibre.ui

import androidx.compose.runtime.Composable
import co.asssie.qrlibre.BuildConfig

/** First-run onboarding for the full and lite editions. */
@Composable
internal fun QrLibreOnboardingGate(
    state: QrLibreAppState,
    notificationAccess: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onOnboardingSeen: () -> Unit,
) {
    if (BuildConfig.LITE) {
        LiteOnboardingScreen(
            onSkip = {
                onOnboardingSeen()
                state.showOnboarding = false
            },
            onFinish = { openPairing ->
                onOnboardingSeen()
                if (openPairing) {
                    state.validationParent = Dest.HISTORY
                    state.requestValidation()
                }
                state.showOnboarding = false
            },
        )
    } else {
        OnboardingScreen(
            notificationAccess = notificationAccess,
            pairingAvailable = BuildConfig.SPEAKER_ENABLED,
            displayAvailable = BuildConfig.DISPLAY_ENABLED,
            onOpenNotificationSettings = onOpenNotificationSettings,
            onSkip = {
                onOnboardingSeen()
                state.showOnboarding = false
            },
            onFinish = { openPairing ->
                onOnboardingSeen()
                if (openPairing) {
                    state.dest = Dest.PAIRING
                }
                state.showOnboarding = false
            },
        )
    }
}

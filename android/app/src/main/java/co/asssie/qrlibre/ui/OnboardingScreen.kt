package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.persistence.OfficialInstall

/**
 * Ordered first-run pages. Kept pure so the transition is unit-tested without
 * Compose.
 */
internal enum class OnboardingStep {
    VALUE,
    RADAR,
    ACCESS,
    PAIR,
    ;

    /** The step after this one among the ones this build shows, or null at the end. */
    fun next(pairingAvailable: Boolean): OnboardingStep? {
        val shown = steps(pairingAvailable)
        return shown.getOrNull(shown.indexOf(this) + 1)
    }

    companion object {
        /** Without the two-phone mode there is nothing to offer in [PAIR]. */
        fun steps(pairingAvailable: Boolean): List<OnboardingStep> =
            entries.filter { it != PAIR || pairingAvailable }
    }
}

/**
 * First-run introduction shown before the main surface. It is deliberately
 * short and skippable: the value, the monthly 4x1000 radar, the notification
 * access Android requires and the optional second device, when this build
 * offers it. The app never asks for an account or the internet here.
 */
@Composable
internal fun OnboardingScreen(
    notificationAccess: Boolean,
    pairingAvailable: Boolean,
    displayAvailable: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onSkip: () -> Unit,
    onFinish: (openPairing: Boolean) -> Unit,
) {
    var stepIndex by rememberSaveable { mutableStateOf(0) }
    val context = LocalContext.current
    val official = remember(context) { OfficialInstall.isOfficial(context) }
    val steps = OnboardingStep.steps(pairingAvailable)
    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    val advance: () -> Unit = {
        val next = step.next(pairingAvailable)
        if (next == null) onFinish(false) else stepIndex = steps.indexOf(next)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            BackHandler(enabled = stepIndex > 0) { stepIndex -= 1 }
            OnboardingTopBar(
                onBack = if (stepIndex > 0) ({ stepIndex -= 1 }) else null,
                onSkip = onSkip,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                val stepLabel = stringResource(R.string.onboarding_step, stepIndex + 1, steps.size)
                when (step) {
                    OnboardingStep.VALUE -> OnboardingStepHeader(
                        stepLabel = stepLabel,
                        iconRes = R.drawable.ic_bell,
                        title = stringResource(R.string.onboarding_value_title),
                        body = stringResource(R.string.onboarding_value_body),
                    ) {
                        Spacer(Modifier.height(20.dp))
                        OnboardingNote(stringResource(R.string.onboarding_privacy))
                        if (official) {
                            Spacer(Modifier.height(12.dp))
                            OfficialSealBadge()
                        }
                    }

                    OnboardingStep.RADAR -> OnboardingStepHeader(
                        stepLabel = stepLabel,
                        iconRes = R.drawable.ic_portfolio,
                        title = stringResource(R.string.onboarding_radar_title),
                        body = stringResource(R.string.onboarding_radar_body),
                    )

                    OnboardingStep.ACCESS -> OnboardingStepHeader(
                        stepLabel = stepLabel,
                        iconRes = R.drawable.ic_device,
                        title = stringResource(R.string.onboarding_access_title),
                        body = stringResource(R.string.onboarding_access_body),
                    ) {
                        Spacer(Modifier.height(20.dp))
                        AccessStatus(notificationAccess)
                    }

                    OnboardingStep.PAIR -> OnboardingStepHeader(
                        stepLabel = stepLabel,
                        iconRes = R.drawable.ic_qr,
                        title = stringResource(
                            if (displayAvailable) {
                                R.string.onboarding_pair_title
                            } else {
                                R.string.onboarding_pair_title_phones
                            },
                        ),
                        body = stringResource(
                            if (displayAvailable) {
                                R.string.onboarding_pair_body
                            } else {
                                R.string.onboarding_pair_body_phones
                            },
                        ),
                    )
                }
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                OnboardingProgress(
                    current = stepIndex + 1,
                    total = steps.size,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                when (step) {
                    OnboardingStep.VALUE -> OnboardingPrimaryButton(
                        text = stringResource(R.string.onboarding_start),
                        onClick = advance,
                    )

                    OnboardingStep.RADAR -> OnboardingPrimaryButton(
                        text = stringResource(R.string.onboarding_continue),
                        onClick = advance,
                    )

                    OnboardingStep.ACCESS -> {
                        if (notificationAccess) {
                            OnboardingPrimaryButton(
                                text = stringResource(R.string.onboarding_continue),
                                onClick = advance,
                            )
                        } else {
                            OnboardingPrimaryButton(
                                text = stringResource(R.string.onboarding_access_button),
                                onClick = onOpenNotificationSettings,
                            )
                            Spacer(Modifier.height(8.dp))
                            OnboardingSecondaryButton(
                                text = stringResource(R.string.onboarding_continue),
                                onClick = advance,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    OnboardingStep.PAIR -> {
                        OnboardingPrimaryButton(
                            text = stringResource(R.string.onboarding_pair_button),
                            onClick = { onFinish(true) },
                        )
                        Spacer(Modifier.height(8.dp))
                        OnboardingSecondaryButton(
                            text = stringResource(R.string.onboarding_pair_skip),
                            onClick = { onFinish(false) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            BrandFooter(
                onOpenTikTok = { openTikTok(context) },
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun AccessStatus(granted: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (granted) QrLibreColors.Green else MaterialTheme.colorScheme.outline),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(
                if (granted) R.string.onboarding_access_granted else R.string.onboarding_access_pending,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

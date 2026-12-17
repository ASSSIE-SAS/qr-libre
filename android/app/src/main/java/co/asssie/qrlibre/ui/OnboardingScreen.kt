package co.asssie.qrlibre.ui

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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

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
 * short and skippable: the value, the notification access Android requires and
 * the optional second device, when this build offers it. The app never asks for
 * an account or the internet here.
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
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onSkip) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = when (step) {
                        OnboardingStep.VALUE -> stringResource(R.string.onboarding_value_title)
                        OnboardingStep.RADAR -> stringResource(R.string.onboarding_value_title)
                        OnboardingStep.ACCESS -> stringResource(R.string.onboarding_access_title)
                        OnboardingStep.PAIR -> stringResource(
                            if (displayAvailable) {
                                R.string.onboarding_pair_title
                            } else {
                                R.string.onboarding_pair_title_phones
                            },
                        )
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = when (step) {
                        OnboardingStep.VALUE -> stringResource(R.string.onboarding_value_body)
                        OnboardingStep.RADAR -> stringResource(R.string.onboarding_value_body)
                        OnboardingStep.ACCESS -> stringResource(R.string.onboarding_access_body)
                        OnboardingStep.PAIR -> stringResource(
                            if (displayAvailable) {
                                R.string.onboarding_pair_body
                            } else {
                                R.string.onboarding_pair_body_phones
                            },
                        )
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (step == OnboardingStep.VALUE) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.onboarding_privacy),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (step == OnboardingStep.ACCESS) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = if (notificationAccess) {
                            stringResource(R.string.onboarding_access_granted)
                        } else {
                            stringResource(R.string.onboarding_access_pending)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    steps.forEach { indicator ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (indicator == step) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                        )
                    }
                }
                when (step) {
                    OnboardingStep.VALUE,
                    OnboardingStep.RADAR,
                    -> Button(
                        onClick = advance,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.onboarding_start))
                    }

                    OnboardingStep.ACCESS -> {
                        if (!notificationAccess) {
                            Button(
                                onClick = onOpenNotificationSettings,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.onboarding_access_button))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Button(
                            onClick = advance,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.onboarding_continue))
                        }
                    }

                    OnboardingStep.PAIR -> {
                        Button(
                            onClick = { onFinish(true) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.onboarding_pair_button))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { onFinish(false) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.onboarding_pair_skip))
                        }
                    }
                }
            }
        }
    }
}

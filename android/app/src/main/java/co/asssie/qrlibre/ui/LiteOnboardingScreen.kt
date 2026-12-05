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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

/**
 * First-run pages for the lite edition: it never asks for notification access,
 * so the flow is only the email path. Kept pure so the transition is tested
 * without Compose.
 */
internal enum class LiteOnboardingStep {
    VALUE,
    LINK,
    READY,
    ;

    fun next(): LiteOnboardingStep? = when (this) {
        VALUE -> LINK
        LINK -> READY
        READY -> null
    }
}

/**
 * The lite first run: three short pages that end on the email pairing. It is
 * the "siguiente, siguiente" the owner asked for, instead of one long screen
 * with the whole explanation.
 */
@Composable
internal fun LiteOnboardingScreen(
    onSkip: () -> Unit,
    onFinish: (openPairing: Boolean) -> Unit,
) {
    var stepIndex by rememberSaveable { mutableStateOf(0) }
    val step = LiteOnboardingStep.entries[stepIndex.coerceIn(0, LiteOnboardingStep.entries.lastIndex)]
    BackHandler(enabled = stepIndex > 0) { stepIndex -= 1 }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stepIndex > 0) {
                    TextButton(onClick = { stepIndex -= 1 }) {
                        Text(stringResource(R.string.nav_back))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onSkip) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(
                        R.string.lite_onboarding_step,
                        stepIndex + 1,
                        LiteOnboardingStep.entries.size,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when (step) {
                        LiteOnboardingStep.VALUE -> stringResource(R.string.lite_onboarding_value_title)
                        LiteOnboardingStep.LINK -> stringResource(R.string.lite_onboarding_link_title)
                        LiteOnboardingStep.READY -> stringResource(R.string.lite_onboarding_ready_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = when (step) {
                        LiteOnboardingStep.VALUE -> stringResource(R.string.lite_onboarding_value_body)
                        LiteOnboardingStep.LINK -> stringResource(R.string.lite_onboarding_link_body)
                        LiteOnboardingStep.READY -> stringResource(R.string.lite_onboarding_ready_body)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (step == LiteOnboardingStep.VALUE) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.onboarding_privacy),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (step == LiteOnboardingStep.LINK) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.lite_onboarding_link_hint),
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
                    LiteOnboardingStep.entries.forEach { indicator ->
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
                    LiteOnboardingStep.VALUE,
                    LiteOnboardingStep.LINK,
                    -> Button(
                        onClick = { step.next()?.let { stepIndex = it.ordinal } },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.lite_onboarding_next))
                    }

                    LiteOnboardingStep.READY -> {
                        Button(
                            onClick = { onFinish(true) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.lite_onboarding_connect))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { onFinish(false) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.lite_onboarding_later))
                        }
                    }
                }
            }
        }
    }
}

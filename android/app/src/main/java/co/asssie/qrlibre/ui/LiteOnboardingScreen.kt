package co.asssie.qrlibre.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.persistence.OfficialInstall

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
    val context = LocalContext.current
    val official = remember(context) { OfficialInstall.isOfficial(context) }
    val steps = LiteOnboardingStep.entries
    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    BackHandler(enabled = stepIndex > 0) { stepIndex -= 1 }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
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
                    LiteOnboardingStep.VALUE -> OnboardingStepHeader(
                        stepLabel = stepLabel,
                        iconRes = R.drawable.ic_bell,
                        title = stringResource(R.string.lite_onboarding_value_title),
                        body = stringResource(R.string.lite_onboarding_value_body),
                    ) {
                        Spacer(Modifier.height(20.dp))
                        OnboardingNote(stringResource(R.string.onboarding_privacy))
                        if (official) {
                            Spacer(Modifier.height(12.dp))
                            OfficialSealBadge()
                        }
                    }

                    LiteOnboardingStep.LINK -> OnboardingStepHeader(
                        stepLabel = stepLabel,
                        iconRes = R.drawable.ic_device,
                        title = stringResource(R.string.lite_onboarding_link_title),
                        body = stringResource(R.string.lite_onboarding_link_body),
                    ) {
                        Spacer(Modifier.height(20.dp))
                        OnboardingNote(stringResource(R.string.lite_onboarding_link_hint))
                    }

                    LiteOnboardingStep.READY -> OnboardingStepHeader(
                        stepLabel = stepLabel,
                        iconRes = R.drawable.ic_qr,
                        title = stringResource(R.string.lite_onboarding_ready_title),
                        body = stringResource(R.string.lite_onboarding_ready_body),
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
                    LiteOnboardingStep.VALUE,
                    LiteOnboardingStep.LINK,
                    -> OnboardingPrimaryButton(
                        text = stringResource(R.string.lite_onboarding_next),
                        onClick = { step.next()?.let { stepIndex = it.ordinal } },
                    )

                    LiteOnboardingStep.READY -> {
                        OnboardingPrimaryButton(
                            text = stringResource(R.string.lite_onboarding_connect),
                            onClick = { onFinish(true) },
                        )
                        Spacer(Modifier.height(8.dp))
                        OnboardingSecondaryButton(
                            text = stringResource(R.string.lite_onboarding_later),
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

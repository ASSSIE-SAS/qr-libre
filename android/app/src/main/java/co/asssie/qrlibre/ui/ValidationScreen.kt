package co.asssie.qrlibre.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

internal data class ValidationStep(@StringRes val title: Int, @StringRes val body: Int)

/**
 * The educational order matters: the forwarding address comes before the
 * token, because the token is for reading, never for forwarding.
 */
internal val validationSteps = listOf(
    ValidationStep(R.string.validation_step_email_title, R.string.validation_step_email_body),
    ValidationStep(R.string.validation_step_forward_title, R.string.validation_step_forward_body),
    ValidationStep(R.string.validation_step_token_title, R.string.validation_step_token_body),
)

internal val validationTokenPoints = listOf(
    R.string.validation_token_forward,
    R.string.validation_token_scope,
    R.string.validation_token_server,
    R.string.validation_token_not_proof,
)

/**
 * Explains the email-confirmation phase without enabling it: the app still has
 * no internet permission and sends nothing. It separates the ingest address
 * (forwarding) from the merchant token (reading).
 */
@Composable
internal fun ValidationScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.validation_headline),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.validation_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
            validationSteps.forEachIndexed { index, step ->
                ValidationStepCard(number = index + 1, step = step)
                if (index < validationSteps.lastIndex) {
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.validation_token_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            validationTokenPoints.forEach { point ->
                Row(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(QrLibreColors.Lime),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(point),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            FlatCard(containerColor = QrLibreColors.LimeSoft) {
                Text(
                    text = stringResource(R.string.validation_status),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.OnLime,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ValidationStepCard(number: Int, step: ValidationStep) {
    FlatCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(QrLibreColors.LimeSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = QrLibreColors.OnLime,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(step.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = stringResource(step.body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

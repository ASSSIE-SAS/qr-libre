package co.asssie.qrlibre.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.ext.ExtensionDisclosure
import co.asssie.qrlibre.ext.QrLibreExtension
import java.util.ServiceLoader

internal data class PrivacySection(
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    @StringRes val body: Int,
)

/**
 * Authored in display order; the privacy screen renders exactly these sections.
 * The external display is only named where it can be paired.
 */
internal fun privacySections(displayAvailable: Boolean): List<PrivacySection> =
    listOf(
        PrivacySection(
            R.drawable.ic_device,
            R.string.privacy_stays_title,
            if (displayAvailable) R.string.privacy_stays_body else R.string.privacy_stays_body_phones,
        ),
        PrivacySection(R.drawable.ic_eye, R.string.privacy_email_title, R.string.privacy_email_body),
        PrivacySection(R.drawable.ic_eye, R.string.privacy_reads_title, R.string.privacy_reads_body),
        PrivacySection(R.drawable.ic_warning, R.string.privacy_limit_title, R.string.privacy_limit_body),
        PrivacySection(R.drawable.ic_trash, R.string.privacy_delete_title, R.string.privacy_delete_body),
        PrivacySection(R.drawable.ic_privacy, R.string.privacy_identity_title, R.string.privacy_identity_body),
    )

@Composable
internal fun PrivacyScreen(
    displayAvailable: Boolean,
    onBack: () -> Unit,
) {
    val extension = remember { ServiceLoader.load(QrLibreExtension::class.java).firstOrNull() }
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.privacy_headline),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.privacy_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                privacySections(displayAvailable).forEach { section ->
                    PrivacySectionCard(section)
                }
                extension?.PrivacyDisclosure()?.let { disclosure ->
                    ExtensionDisclosureCard(disclosure)
                }
                ClosingLine()
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.privacy_source),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PrivacySectionCard(section: PrivacySection) {
    PrivacyCard(
        icon = section.icon,
        title = stringResource(section.title),
        body = stringResource(section.body),
    )
}

@Composable
private fun ExtensionDisclosureCard(disclosure: ExtensionDisclosure) {
    PrivacyCard(
        icon = R.drawable.ic_qr,
        title = disclosure.title,
        body = disclosure.body,
    )
}

@Composable
private fun PrivacyCard(
    @DrawableRes icon: Int,
    title: String,
    body: String,
) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(QrLibreColors.LimeSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = QrLibreColors.OnLimeSoft,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ClosingLine() {
    FlatCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = QrLibreColors.LimeSoft,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_device),
                contentDescription = null,
                tint = QrLibreColors.OnLimeSoft,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.privacy_closing),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = QrLibreColors.OnLimeSoft,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

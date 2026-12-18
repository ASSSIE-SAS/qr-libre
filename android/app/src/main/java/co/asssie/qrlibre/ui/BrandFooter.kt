package co.asssie.qrlibre.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

/** Brand footer shared by onboarding and settings. */
@Composable
internal fun BrandFooter(
    onOpenTikTok: () -> Unit,
    modifier: Modifier = Modifier,
    showTikTok: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.by_asssie_mono),
                contentDescription = stringResource(R.string.brand_by_asssie),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.height(18.dp),
            )
            if (showTikTok) {
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onOpenTikTok) {
                    Text(
                        text = TIKTOK_HANDLE,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

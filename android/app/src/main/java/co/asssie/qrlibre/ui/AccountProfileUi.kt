@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.AccountProfileResult

private const val PILL_CORNER_PERCENT = 50

internal fun profileErrorMessage(
    context: Context,
    result: AccountProfileResult,
): String =
    when (result) {
        is AccountProfileResult.Success -> ""
        AccountProfileResult.Unauthorized -> context.getString(R.string.account_session_ended)
        AccountProfileResult.UpgradeRequired -> context.getString(R.string.validation_upgrade_required)
        AccountProfileResult.Conflict,
        AccountProfileResult.Unavailable,
        -> context.getString(R.string.account_register_unavailable)
    }

@Composable
internal fun AccountSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
internal fun AccountStatusPill(
    text: String,
    positive: Boolean,
) {
    val pillColor =
        if (positive) {
            QrLibreColors.LimeSoft
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(PILL_CORNER_PERCENT))
                .background(pillColor)
                .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (positive) QrLibreColors.OnLimeSoft else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

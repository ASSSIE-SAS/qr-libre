@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val AVATAR_JPEG_QUALITY = 90
private const val AVATAR_SIZE_DP = 96
private const val AVATAR_BADGE_DP = 28
private const val AVATAR_BADGE_INSET_DP = 12

/** Saves the picked image locally; false when it cannot be read or stored. */
internal fun saveProfileAvatar(
    context: Context,
    uri: Uri,
): Boolean {
    val bitmap = decodeAvatar(context, uri) ?: return false
    // An HDR gain map would be written as a second image after the photo.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) bitmap.gainmap = null
    val image = ByteArrayOutputStream()
    val compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, AVATAR_JPEG_QUALITY, image)
    return compressed && ProfileStore(context.applicationContext).saveAvatar(image.toByteArray())
}

@Composable
internal fun rememberAccountAvatarPicker(
    onPicked: (Uri) -> Unit,
    onUnavailable: () -> Unit,
): () -> Unit {
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) onPicked(uri)
        }
    return {
        try {
            pick.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        } catch (_: Exception) {
            onUnavailable()
        }
    }
}

@Composable
private fun AccountAvatarPicker(
    state: AccountScreenState,
    fallbackName: String,
    onPick: () -> Unit,
) {
    val changeLabel = stringResource(R.string.account_change_photo)
    val name = state.name.trim().ifEmpty { fallbackName }
    Box(
        modifier =
            Modifier
                .size(AVATAR_SIZE_DP.dp)
                .clip(CircleShape)
                .clickable(enabled = !state.avatarSaving, role = Role.Button, onClick = onPick)
                .semantics { contentDescription = changeLabel },
    ) {
        ProfileAvatar(
            name = name,
            size = AVATAR_SIZE_DP.dp,
            avatarKey = state.avatarKey,
            textStyle = MaterialTheme.typography.headlineMedium,
        )
        EditBadge(Modifier.align(Alignment.BottomEnd))
        if (state.avatarSaving) AvatarProgress()
    }
}

@Composable
private fun EditBadge(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(AVATAR_BADGE_INSET_DP.dp)
                .size(AVATAR_BADGE_DP.dp)
                .clip(CircleShape)
                .background(QrLibreColors.Card),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_edit),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun BoxScope.AvatarProgress() {
    Box(
        modifier =
            Modifier
                .matchParentSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.onSurface,
            strokeWidth = 2.dp,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun AccountNameRow(
    state: AccountScreenState,
    fallbackName: String,
) {
    val editLabel = stringResource(R.string.account_edit_name)
    val displayName = state.name.trim().ifEmpty { fallbackName }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    enabled = !state.busy,
                    onClickLabel = editLabel,
                    role = Role.Button,
                    onClick = state::openNameEditor,
                ).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = displayName,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.ic_edit),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun AccountSavedBadge() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(QrLibreColors.Green),
        )
        Text(
            text = stringResource(R.string.account_name_saved),
            style = MaterialTheme.typography.bodySmall,
            color = QrLibreColors.Green,
        )
    }
}

@Composable
internal fun AccountHeaderCard(
    state: AccountScreenState,
    fallbackName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launchPicker =
        rememberAccountAvatarPicker(
            onPicked = { uri ->
                state.beginAvatarSave()
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { saveProfileAvatar(context, uri) }
                    state.finishAvatarSave(ok)
                }
            },
            onUnavailable = state::reportAvatarError,
        )
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountAvatarPicker(state = state, fallbackName = fallbackName, onPick = launchPicker)
                Spacer(Modifier.width(16.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    AccountNameRow(state = state, fallbackName = fallbackName)
                    if (state.accountEmail.isNotBlank()) {
                        Text(
                            text = state.accountEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.saved) AccountSavedBadge()
                }
            }
            if (state.avatarSaving) {
                Text(
                    text = stringResource(R.string.account_photo_processing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.avatarError) {
                Text(
                    text = stringResource(R.string.account_photo_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.DangerText,
                )
            }
        }
    }
}

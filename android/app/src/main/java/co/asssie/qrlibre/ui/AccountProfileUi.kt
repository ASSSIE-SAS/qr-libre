@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.AccountProfile
import co.asssie.qrlibre.data.network.AccountProfileResult
import co.asssie.qrlibre.data.preferences.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

private const val AVATAR_MAX_PX = 256
private const val AVATAR_SAMPLE_STEP = 2
private const val AVATAR_JPEG_QUALITY = 90
private const val AVATAR_SIZE_DP = 104
private const val LOCKED_AVATAR_ALPHA = 0.4f
private const val PILL_CORNER_PERCENT = 50

/** Email cached in Mi cuenta, used to prefill legacy validation screens. */
internal fun accountEmail(context: Context): String = ProfileStore(context).email().orEmpty()

private fun avatarSampleSize(bounds: BitmapFactory.Options): Int {
    var sample = AVATAR_SAMPLE_STEP
    val limit = AVATAR_MAX_PX * AVATAR_SAMPLE_STEP
    while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) {
        sample *= AVATAR_SAMPLE_STEP
    }
    return sample
}

private fun decodeAvatar(
    context: Context,
    uri: Uri,
): Bitmap? =
    runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // `decodeStream` returns null when only measuring, so the size in `bounds`
        // is the proof that the image could be read.
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val options = BitmapFactory.Options().apply { inSampleSize = avatarSampleSize(bounds) }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull()

private fun saveProfileAvatar(
    context: Context,
    uri: Uri,
) {
    val bitmap = decodeAvatar(context, uri) ?: return
    val file = ProfileStore(context).avatarFile()
    try {
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, AVATAR_JPEG_QUALITY, it) }
    } catch (_: Exception) {
        file.delete()
    }
}

@Composable
internal fun rememberAccountAvatarPicker(onPicked: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                withContext(Dispatchers.IO) { saveProfileAvatar(context, uri) }
                onPicked()
            }
        }
    return {
        try {
            pick.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        } catch (_: Exception) {
            // No photo picker available: the current avatar stays.
        }
    }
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

@Composable
private fun AccountAvatarPicker(
    name: String,
    fallbackName: String,
    avatarKey: Int,
    onPick: () -> Unit,
) {
    val changeLabel = stringResource(R.string.account_change_photo)
    Box(
        modifier =
            Modifier
                .clickable(onClickLabel = changeLabel, role = Role.Button, onClick = onPick)
                .semantics { contentDescription = changeLabel },
    ) {
        ProfileAvatar(
            name = name.trim().ifEmpty { fallbackName },
            size = AVATAR_SIZE_DP.dp,
            avatarKey = avatarKey,
            textStyle = MaterialTheme.typography.headlineLarge,
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(QrLibreColors.Card),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_edit),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LockedAvatar(
    name: String,
    fallbackName: String,
) {
    ProfileAvatar(
        name = name.trim().ifEmpty { fallbackName },
        size = AVATAR_SIZE_DP.dp,
        textStyle = MaterialTheme.typography.headlineLarge,
        modifier = Modifier.alpha(LOCKED_AVATAR_ALPHA),
    )
}

@Composable
private fun AccountNameField(
    name: String,
    fallbackName: String,
    enabled: Boolean,
    onNameChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text(stringResource(R.string.account_name_label)) },
        placeholder = { Text(fallbackName) },
        trailingIcon =
            if (enabled) {
                {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(R.string.account_edit_name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                null
            },
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LockedEmailField(email: String) {
    OutlinedTextField(
        value = email,
        onValueChange = {},
        label = { Text(stringResource(R.string.account_email_account)) },
        singleLine = true,
        enabled = false,
        readOnly = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AccountEmailSummary(email: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.account_email_account),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = email,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.size(12.dp))
        AccountStatusPill(
            text = stringResource(R.string.account_email_verified),
            positive = true,
        )
    }
}

@Composable
private fun profileErrorMessage(
    context: Context,
    result: AccountProfileResult,
): String =
    when (result) {
        is AccountProfileResult.Success -> ""
        AccountProfileResult.Unauthorized -> context.getString(R.string.account_session_ended)
        AccountProfileResult.UpgradeRequired ->
            context.getString(R.string.validation_upgrade_required)
        AccountProfileResult.Conflict,
        AccountProfileResult.Unavailable,
        -> context.getString(R.string.account_register_unavailable)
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
internal fun AccountProfileCard(
    state: AccountScreenState,
    fallbackName: String,
) {
    val context = LocalContext.current
    val launchPicker = rememberAccountAvatarPicker { state.onAvatarPicked() }
    state.error?.let { result ->
        ValidationNotice(
            message = profileErrorMessage(context, result),
            isError = true,
        )
        Spacer(Modifier.height(12.dp))
    }
    Text(
        text = stringResource(R.string.account_profile_section),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccountAvatarPicker(
                name = state.name,
                fallbackName = fallbackName,
                avatarKey = state.avatarKey,
                onPick = launchPicker,
            )
            AccountNameField(
                name = state.name,
                fallbackName = fallbackName,
                enabled = true,
                onNameChange = state::updateName,
            )
            AccountEmailSummary(email = state.accountEmail)
            Button(
                onClick = state::saveName,
                enabled = state.canSaveName(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.account_save))
            }
            if (state.saved) {
                AccountSavedBadge()
            }
        }
    }
}

@Composable
private fun ValidationStatusRow(validationEmail: String?) {
    if (validationEmail == null) {
        Text(
            text = stringResource(R.string.account_email_validation_none),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = validationEmail,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(10.dp))
        AccountStatusPill(
            text = stringResource(R.string.account_validation_linked),
            positive = true,
        )
    }
}

@Composable
private fun ValidationAction(
    validationEmail: String?,
    profile: AccountProfile?,
    busy: Boolean,
    onOpenValidation: () -> Unit,
    onUnlink: () -> Unit,
) {
    if (validationEmail != null) {
        TextButton(
            onClick = onUnlink,
            enabled = !busy,
        ) {
            Text(
                text = stringResource(R.string.account_unlink),
                color = QrLibreColors.DangerText,
            )
        }
    } else {
        Button(
            onClick = onOpenValidation,
            enabled = profile != null && !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.account_link_merchant))
        }
    }
}

@Composable
internal fun AccountValidationCard(
    profile: AccountProfile?,
    busy: Boolean,
    unlinkError: Boolean,
    onOpenValidation: () -> Unit,
    onUnlink: () -> Unit,
) {
    val validationEmail = accountValidationEmail(profile)
    Text(
        text = stringResource(R.string.account_email_validation),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ValidationStatusRow(validationEmail = validationEmail)
            Text(
                text = stringResource(R.string.account_validation_helper),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (unlinkError) {
                Text(
                    text = stringResource(R.string.account_unlink_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = QrLibreColors.DangerText,
                )
            }
            ValidationAction(
                validationEmail = validationEmail,
                profile = profile,
                busy = busy,
                onOpenValidation = onOpenValidation,
                onUnlink = onUnlink,
            )
        }
    }
}

@Composable
internal fun AccountLogoutButton(
    busy: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        border = BorderStroke(1.dp, QrLibreColors.DangerText.copy(alpha = 0.45f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = QrLibreColors.DangerText),
    ) {
        Text(stringResource(R.string.account_logout))
    }
}

@Composable
internal fun LockedAccountContent(
    state: AccountScreenState,
    fallbackName: String,
    onOpenRegister: () -> Unit,
) {
    val name = state.profileStore.name().orEmpty()
    val email = state.profileStore.email().orEmpty()
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LockedAvatar(name = name, fallbackName = fallbackName)
        if (state.sessionExpired) {
            ValidationNotice(
                message = stringResource(R.string.account_session_ended),
                isError = true,
            )
        }
        AccentBand(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.account_locked_notice),
                style = MaterialTheme.typography.bodyMedium,
                color = QrLibreColors.OnLimeSoft,
            )
            Text(
                text = stringResource(R.string.account_locked_support),
                style = MaterialTheme.typography.bodySmall,
                color = QrLibreColors.OnLimeSoft,
            )
        }
        FlatCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccountNameField(
                    name = name,
                    fallbackName = fallbackName,
                    enabled = false,
                    onNameChange = {},
                )
                LockedEmailField(email = email)
            }
        }
        Button(
            onClick = onOpenRegister,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.account_register_title))
        }
    }
}

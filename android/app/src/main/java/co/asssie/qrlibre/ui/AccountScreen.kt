@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsBitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (boundsBitmap == null) return null
    val options = BitmapFactory.Options().apply { inSampleSize = avatarSampleSize(bounds) }
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}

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
    TextButton(onClick = onPick) {
        Text(changeLabel)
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
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun AccountEmailField(
    email: String,
    enabled: Boolean,
) {
    OutlinedTextField(
        value = email,
        onValueChange = {},
        label = { Text(stringResource(R.string.account_email_account)) },
        singleLine = true,
        enabled = enabled,
        readOnly = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun LinkedMerchantRow(
    email: String,
    busy: Boolean,
    onUnlink: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = email,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onUnlink,
            enabled = !busy,
        ) {
            Text(stringResource(R.string.account_unlink))
        }
    }
}

@Composable
private fun AccountValidationSection(
    profile: AccountProfile?,
    busy: Boolean,
    unlinkError: Boolean,
    onOpenValidation: () -> Unit,
    onUnlink: () -> Unit,
) {
    val validationEmail = accountValidationEmail(profile)
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.account_email_validation),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (validationEmail != null) {
                LinkedMerchantRow(email = validationEmail, busy = busy, onUnlink = onUnlink)
            } else {
                Text(
                    text = stringResource(R.string.account_email_validation_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = onOpenValidation,
                    enabled = profile != null,
                ) {
                    Text(stringResource(R.string.account_link_merchant))
                }
            }
        }
    }
    if (unlinkError) {
        Text(
            text = stringResource(R.string.account_unlink_error),
            style = MaterialTheme.typography.bodySmall,
            color = QrLibreColors.DangerText,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun UnlinkMerchantDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_unlink_title)) },
        text = { Text(stringResource(R.string.account_unlink_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.account_unlink_confirm),
                    color = QrLibreColors.DangerText,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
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
private fun rememberAvatarPicker(onPicked: () -> Unit): () -> Unit {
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
private fun LockedAccountBody(
    modifier: Modifier,
    state: AccountScreenState,
    onOpenRegister: () -> Unit,
) {
    val fallbackName = stringResource(R.string.profile_default_name)
    val name = state.profileStore.name().orEmpty()
    val email = state.profileStore.email().orEmpty()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LockedAvatar(name = name, fallbackName = fallbackName)
        Spacer(Modifier.height(12.dp))
        AccountNameField(
            name = name,
            fallbackName = fallbackName,
            enabled = false,
            onNameChange = {},
        )
        AccountEmailField(email = email, enabled = false)
        if (state.sessionExpired) {
            Text(
                text = stringResource(R.string.account_session_ended),
                style = MaterialTheme.typography.bodyMedium,
                color = QrLibreColors.DangerText,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        Text(
            text = stringResource(R.string.account_locked_notice),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 14.dp),
        )
        Button(
            onClick = onOpenRegister,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.account_register_title))
        }
    }
}

@Composable
private fun AccountSaveSection(state: AccountScreenState) {
    val context = LocalContext.current
    state.error?.let { result ->
        Text(
            text = profileErrorMessage(context, result),
            style = MaterialTheme.typography.bodyMedium,
            color = QrLibreColors.DangerText,
            modifier = Modifier.padding(bottom = 10.dp),
        )
    }
    Button(
        onClick = state::saveName,
        enabled = !state.busy && state.name.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.account_save))
    }
    if (state.saved) {
        Text(
            text = stringResource(R.string.account_name_saved),
            style = MaterialTheme.typography.bodySmall,
            color = QrLibreColors.Green,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ActiveAccountBody(
    modifier: Modifier,
    state: AccountScreenState,
    onOpenValidation: () -> Unit,
) {
    val fallbackName = stringResource(R.string.profile_default_name)
    val launchPicker = rememberAvatarPicker { state.onAvatarPicked() }
    var showUnlinkDialog by remember { mutableStateOf(false) }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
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
        AccountEmailField(email = state.accountEmail, enabled = true)
        AccountSaveSection(state)
        Spacer(Modifier.height(14.dp))
        AccountValidationSection(
            profile = state.profile,
            busy = state.busy,
            unlinkError = state.unlinkError,
            onOpenValidation = onOpenValidation,
            onUnlink = { showUnlinkDialog = true },
        )
        Spacer(Modifier.height(10.dp))
        TextButton(
            onClick = state::logout,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.account_logout),
                color = QrLibreColors.DangerText,
            )
        }
    }
    if (showUnlinkDialog) {
        UnlinkMerchantDialog(
            onDismiss = { showUnlinkDialog = false },
            onConfirm = {
                showUnlinkDialog = false
                state.unlinkMerchant()
            },
        )
    }
}

@Composable
private fun AccountBody(
    modifier: Modifier,
    onOpenValidation: () -> Unit,
    onOpenRegister: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(context) { AccountScreenState(context, scope) }
    val session = state.session
    LaunchedEffect(session?.token) {
        state.loadProfile()
    }
    if (session == null) {
        LockedAccountBody(
            modifier = modifier,
            state = state,
            onOpenRegister = onOpenRegister,
        )
    } else {
        ActiveAccountBody(
            modifier = modifier,
            state = state,
            onOpenValidation = onOpenValidation,
        )
    }
}

/** Dedicated Mi cuenta screen: locked until an account session exists. */
@Composable
internal fun AccountScreen(
    onBack: () -> Unit,
    onOpenValidation: () -> Unit,
    onOpenRegister: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_section_account),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        AccountBody(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            onOpenValidation = onOpenValidation,
            onOpenRegister = onOpenRegister,
        )
    }
}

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

private const val AVATAR_MAX_PX = 256
private const val AVATAR_SAMPLE_STEP = 2
private const val AVATAR_JPEG_QUALITY = 90
private const val EMAIL_MAX_CHARS = 254
private const val AVATAR_SIZE_DP = 104

/** Email stored in Mi cuenta, used to prefill the validation screen. */
internal fun accountEmail(context: Context): String = ProfileStore(context).email().orEmpty()

private fun isValidAccountEmail(value: String): Boolean {
    val clean = value.trim()
    return clean.contains('@') && clean.length <= EMAIL_MAX_CHARS
}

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

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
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

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
private fun AccountNameField(
    name: String,
    fallbackName: String,
    onNameChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text(stringResource(R.string.account_name_label)) },
        placeholder = { Text(fallbackName) },
        trailingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_edit),
                contentDescription = stringResource(R.string.account_edit_name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
    Spacer(Modifier.height(12.dp))
}

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
private fun AccountEmailField(
    email: String,
    linked: Boolean,
    onEmailChange: (String) -> Unit,
) {
    if (linked) {
        Text(
            text = stringResource(R.string.account_email_linked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    OutlinedTextField(
        value = email,
        onValueChange = onEmailChange,
        label = { Text(stringResource(R.string.settings_account_email)) },
        trailingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_edit),
                contentDescription = stringResource(R.string.account_edit_email),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
}

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
private fun AccountActions(
    saved: Boolean,
    linked: Boolean,
    email: String,
    onSave: () -> Unit,
    onLink: () -> Unit,
) {
    Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.account_save))
    }
    if (saved) {
        Text(
            text = stringResource(R.string.account_saved),
            style = MaterialTheme.typography.bodySmall,
            color = QrLibreColors.Green,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    if (!linked) {
        TextButton(onClick = onLink, enabled = isValidAccountEmail(email)) {
            Text(stringResource(R.string.account_email_link))
        }
    }
}

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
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

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
private fun AccountBody(
    modifier: Modifier,
    onOpenValidation: () -> Unit,
) {
    val context = LocalContext.current
    val profileStore = remember(context) { ProfileStore(context) }
    val fallbackName = stringResource(R.string.profile_default_name)
    val linked = remember(context) { DeviceTokenStore(context).hasToken() }
    var name by remember(profileStore) { mutableStateOf(profileStore.name().orEmpty()) }
    var email by remember(profileStore) { mutableStateOf(profileStore.email().orEmpty()) }
    var avatarKey by remember { mutableStateOf(0) }
    var saved by remember { mutableStateOf(false) }
    val launchPicker =
        rememberAvatarPicker {
            avatarKey += 1
            saved = false
        }
    val persist: () -> Unit = {
        profileStore.setDisplayName(name)
        if (!linked) profileStore.setEmail(email)
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AccountAvatarPicker(
            name = name,
            fallbackName = fallbackName,
            avatarKey = avatarKey,
            onPick = launchPicker,
        )
        AccountNameField(
            name = name,
            fallbackName = fallbackName,
            onNameChange = {
                name = it.take(PROFILE_NAME_MAX_CHARS)
                saved = false
            },
        )
        AccountEmailField(
            email = email,
            linked = linked,
            onEmailChange = {
                email = it.take(EMAIL_MAX_CHARS)
                saved = false
            },
        )
        AccountActions(
            saved = saved,
            linked = linked,
            email = email,
            onSave = {
                persist()
                saved = true
            },
            onLink = {
                persist()
                onOpenValidation()
            },
        )
    }
}

/** Dedicated Mi cuenta screen: avatar, business name and contact email. */
@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
internal fun AccountScreen(
    onBack: () -> Unit,
    onOpenValidation: () -> Unit,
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
        )
    }
}

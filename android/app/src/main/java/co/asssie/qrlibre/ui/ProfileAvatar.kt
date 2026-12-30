package co.asssie.qrlibre.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.data.preferences.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val PROFILE_NAME_MAX_CHARS = 40

/** The profile avatar: the picked local image when present, initial otherwise. */
@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
internal fun ProfileAvatar(
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    avatarKey: Any? = Unit,
    textStyle: TextStyle = MaterialTheme.typography.titleSmall,
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    // Also reloads when a photo arrives from the account.
    val configVersion by ConfigEvents.version.collectAsStateWithLifecycle()
    LaunchedEffect(avatarKey, configVersion) {
        bitmap =
            withContext(Dispatchers.IO) {
                val file = ProfileStore(context).avatarFile()
                if (file.exists()) BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null
            }
    }
    val image = bitmap
    if (image != null) {
        Image(
            painter = BitmapPainter(image),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape),
        )
    } else {
        Box(
            modifier = modifier.size(size).clip(CircleShape).background(QrLibreColors.Lime),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase().ifEmpty { "Q" },
                style = textStyle,
                fontWeight = FontWeight.Bold,
                color = QrLibreColors.OnLime,
            )
        }
    }
}

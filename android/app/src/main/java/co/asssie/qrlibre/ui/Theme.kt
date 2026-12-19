package co.asssie.qrlibre.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.asssie.qrlibre.R

internal val GeistMonoFamily =
    FontFamily(
        Font(R.font.geist_mono_regular, FontWeight.Normal),
    )

private val GeistFamily =
    FontFamily(
        Font(R.font.geist_regular, FontWeight.Normal),
        Font(R.font.geist_medium, FontWeight.Medium),
        Font(R.font.geist_bold, FontWeight.Bold),
    )

internal val QrLibreLightColors =
    lightColorScheme(
        primary = Color(QrLibreColorValues.Lime),
        onPrimary = Color(QrLibreColorValues.OnLime),
        primaryContainer = Color(QrLibreColorValues.Lime),
        onPrimaryContainer = Color(QrLibreColorValues.OnLime),
        inversePrimary = Color(QrLibreColorValues.Lime),
        secondary = Color(QrLibreColorValues.Green),
        onSecondary = Color(QrLibreColorValues.Card),
        secondaryContainer = Color(QrLibreColorValues.Elevated),
        onSecondaryContainer = Color(QrLibreColorValues.Text),
        tertiary = Color(QrLibreColorValues.Warning),
        onTertiary = Color(QrLibreColorValues.Card),
        tertiaryContainer = Color(QrLibreColorValues.Elevated),
        onTertiaryContainer = Color(QrLibreColorValues.Warning),
        background = Color(QrLibreColorValues.Page),
        onBackground = Color(QrLibreColorValues.Text),
        surface = Color(QrLibreColorValues.Card),
        onSurface = Color(QrLibreColorValues.Text),
        surfaceVariant = Color(QrLibreColorValues.Elevated),
        onSurfaceVariant = Color(QrLibreColorValues.Muted),
        surfaceTint = Color(QrLibreColorValues.Card),
        surfaceBright = Color(QrLibreColorValues.Card),
        surfaceDim = Color(QrLibreColorValues.Page),
        surfaceContainerLowest = Color(QrLibreColorValues.Card),
        surfaceContainerLow = Color(QrLibreColorValues.Card),
        surfaceContainer = Color(QrLibreColorValues.Card),
        surfaceContainerHigh = Color(QrLibreColorValues.Page),
        surfaceContainerHighest = Color(QrLibreColorValues.Divider),
        inverseSurface = Color(QrLibreColorValues.Text),
        inverseOnSurface = Color(QrLibreColorValues.Card),
        error = Color(QrLibreColorValues.Danger),
        onError = Color(QrLibreColorValues.Card),
        errorContainer = Color(0xFFFCEEEE),
        onErrorContainer = Color(QrLibreColorValues.DangerText),
        outline = Color(QrLibreColorValues.SwitchOff),
        outlineVariant = Color(QrLibreColorValues.Divider),
        scrim = Color.Black,
    )

internal val QrLibreDarkColors =
    darkColorScheme(
        primary = Color(QrLibreDarkColorValues.Lime),
        onPrimary = Color(QrLibreDarkColorValues.OnLime),
        primaryContainer = Color(QrLibreDarkColorValues.Lime),
        onPrimaryContainer = Color(QrLibreDarkColorValues.OnLime),
        inversePrimary = Color(QrLibreDarkColorValues.Lime),
        secondary = Color(QrLibreDarkColorValues.Green),
        onSecondary = Color(QrLibreDarkColorValues.Page),
        secondaryContainer = Color(QrLibreDarkColorValues.Elevated),
        onSecondaryContainer = Color(QrLibreDarkColorValues.Text),
        tertiary = Color(QrLibreDarkColorValues.Warning),
        onTertiary = Color(QrLibreDarkColorValues.OnLime),
        tertiaryContainer = Color(QrLibreDarkColorValues.Elevated),
        onTertiaryContainer = Color(QrLibreDarkColorValues.Warning),
        background = Color(QrLibreDarkColorValues.Page),
        onBackground = Color(QrLibreDarkColorValues.Text),
        surface = Color(QrLibreDarkColorValues.Card),
        onSurface = Color(QrLibreDarkColorValues.Text),
        surfaceVariant = Color(QrLibreDarkColorValues.Elevated),
        onSurfaceVariant = Color(QrLibreDarkColorValues.Muted),
        surfaceTint = Color(QrLibreDarkColorValues.Card),
        surfaceBright = Color(QrLibreDarkColorValues.Card),
        surfaceDim = Color(QrLibreDarkColorValues.Page),
        surfaceContainerLowest = Color(QrLibreDarkColorValues.Card),
        surfaceContainerLow = Color(QrLibreDarkColorValues.Card),
        surfaceContainer = Color(QrLibreDarkColorValues.Card),
        surfaceContainerHigh = Color(QrLibreDarkColorValues.Elevated),
        surfaceContainerHighest = Color(QrLibreDarkColorValues.Divider),
        inverseSurface = Color(QrLibreDarkColorValues.Text),
        inverseOnSurface = Color(QrLibreDarkColorValues.Card),
        error = Color(QrLibreDarkColorValues.Danger),
        onError = Color(QrLibreDarkColorValues.OnLime),
        errorContainer = Color(QrLibreDarkColorValues.ErrorContainer),
        onErrorContainer = Color(QrLibreDarkColorValues.OnErrorContainer),
        outline = Color(QrLibreDarkColorValues.SwitchOff),
        outlineVariant = Color(QrLibreDarkColorValues.Divider),
        scrim = Color.Black,
    )

private val QrLibreTypography =
    Typography(
        displayLarge =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 56.sp,
                lineHeight = 58.sp,
                letterSpacing = (-2).sp,
                fontFeatureSettings = "tnum",
            ),
        displayMedium =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 45.sp,
                lineHeight = 48.sp,
                letterSpacing = (-1.5).sp,
                fontFeatureSettings = "tnum",
            ),
        displaySmall =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                lineHeight = 40.sp,
                letterSpacing = (-1).sp,
                fontFeatureSettings = "tnum",
            ),
        headlineLarge =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 38.sp,
                letterSpacing = (-0.8).sp,
            ),
        headlineMedium =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.6).sp,
            ),
        headlineSmall =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                letterSpacing = (-0.4).sp,
            ),
        titleLarge =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.3).sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 17.sp,
                lineHeight = 24.sp,
                letterSpacing = (-0.1).sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
            ),
        bodyLarge =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                letterSpacing = 0.1.sp,
            ),
        bodySmall =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                letterSpacing = 0.1.sp,
            ),
        labelLarge =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        labelMedium =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.4.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = GeistFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 1.2.sp,
            ),
    )

private val QrLibreShapes =
    Shapes(
        extraSmall = RoundedCornerShape(12.dp),
        small = RoundedCornerShape(percent = 50),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(24.dp),
    )

/** Technical text: capture bodies, package names and other machine output. */
internal val MonoBody =
    TextStyle(
        fontFamily = GeistMonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    )

/** Page colour for the system bar scrim in the selected theme. */
internal fun qrLibreScrim(darkTheme: Boolean): Int = if (darkTheme) QrLibreDarkColorValues.Page.toInt() else QrLibreColorValues.Page.toInt()

@Composable
fun QrLibreTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    CompositionLocalProvider(LocalQrLibrePalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) QrLibreDarkColors else QrLibreLightColors,
            typography = QrLibreTypography,
            shapes = QrLibreShapes,
            content = content,
        )
    }
}

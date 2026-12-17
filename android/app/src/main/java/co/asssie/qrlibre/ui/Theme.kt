package co.asssie.qrlibre.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.asssie.qrlibre.R

/**
 * Tokens taken from the reference app's light surface. Only the palette is
 * borrowed; no brand asset or copy comes from there.
 *
 * The ARGB constants are pure [Long] values so the JUnit contrast test can pin
 * the real palette without a Compose or rendering dependency. Production
 * constructs its [Color] values from this single source.
 */
internal object QrLibreColorValues {
    const val Page = 0xFFF7F7F7L
    const val Card = 0xFFFFFFFFL
    const val Elevated = 0xFFF0F0F0L
    const val Divider = 0xFFE7E7E7L
    const val Lime = 0xFFCFFF2EL
    const val OnLime = 0xFF121212L
    const val Green = 0xFF1F7A3DL
    const val Warning = 0xFF8A5A00L
    const val Danger = 0xFFC62828L
    const val DangerText = 0xFFC62828L
    const val Text = 0xFF121212L
    const val Muted = 0xFF6B6B6BL
    const val SwitchOff = 0xFFDEDEDEL

    /**
     * The hero cards are drenched in the brand lime, like the reference
     * fintech look the product follows: ink stays near-black on lime, and
     * secondary hero text uses the darker olive [HeroMuted] so the accent
     * carries the surface without losing readable body copy.
     */
    const val LimeSoft = 0xFFF1FFC4L
    const val HeroSurface = Lime
    const val HeroInk = OnLime
    const val HeroMuted = 0xFF4A4A00L

    /**
     * Technical text (notification bodies, package names). Lime is an accent,
     * never a body-text colour on the light page, so this is a readable grey
     * with roughly 10:1 over white.
     */
    const val CodeText = 0xFF3D3D3DL
}

/**
 * Dark palette tokens. The lime accent stays an accent, while page, cards and
 * surfaces become near-black so the same hierarchy reads clearly at night.
 * Text, muted, success and danger pairs were checked for 4.5:1 contrast by
 * [DarkThemeContrastTest].
 */
internal object QrLibreDarkColorValues {
    const val Page = 0xFF0F1110L
    const val Card = 0xFF171B18L
    const val Elevated = 0xFF222823L
    const val Divider = 0xFF343B35L
    const val Lime = 0xFFCFFF2EL
    const val OnLime = 0xFF121212L
    const val OnLimeSoft = 0xFFF0F3EFL
    const val Green = 0xFF5CD68AL
    const val Warning = 0xFFF0B24AL
    const val Danger = 0xFFFF6B6BL
    const val DangerText = 0xFFFF8A8AL
    const val Text = 0xFFF0F3EFL
    const val Muted = 0xFFA8B0AAL
    const val SwitchOff = 0xFF3B443DL
    const val LimeSoft = 0xFF253014L
    /**
     * At night the lime drench would glare. The dark hero is a deep lime-tinted
     * surface with lime figures: the accent carries the identity while the
     * surface stays night-friendly, like the reference fintech's dark app.
     */
    const val HeroSurface = 0xFF1D2914L
    const val HeroInk = Lime
    const val HeroMuted = 0xFFA9BD93L
    const val CodeText = 0xFFD0D7D1L
    const val ErrorContainer = 0xFF3A1717L
    const val OnErrorContainer = 0xFFFFC9C9L
}

internal data class QrLibrePalette(
    val page: Color,
    val card: Color,
    val elevated: Color,
    val divider: Color,
    val lime: Color,
    val onLime: Color,
    val onLimeSoft: Color,
    val green: Color,
    val warning: Color,
    val danger: Color,
    val dangerText: Color,
    val text: Color,
    val muted: Color,
    val switchOff: Color,
    val codeText: Color,
    val limeSoft: Color,
    val heroSurface: Color,
    val heroInk: Color,
    val heroMuted: Color,
)

private val LightPalette = QrLibrePalette(
    page = Color(QrLibreColorValues.Page),
    card = Color(QrLibreColorValues.Card),
    elevated = Color(QrLibreColorValues.Elevated),
    divider = Color(QrLibreColorValues.Divider),
    lime = Color(QrLibreColorValues.Lime),
    onLime = Color(QrLibreColorValues.OnLime),
    onLimeSoft = Color(QrLibreColorValues.OnLime),
    green = Color(QrLibreColorValues.Green),
    warning = Color(QrLibreColorValues.Warning),
    danger = Color(QrLibreColorValues.Danger),
    dangerText = Color(QrLibreColorValues.DangerText),
    text = Color(QrLibreColorValues.Text),
    muted = Color(QrLibreColorValues.Muted),
    switchOff = Color(QrLibreColorValues.SwitchOff),
    codeText = Color(QrLibreColorValues.CodeText),
    limeSoft = Color(QrLibreColorValues.LimeSoft),
    heroSurface = Color(QrLibreColorValues.HeroSurface),
    heroInk = Color(QrLibreColorValues.HeroInk),
    heroMuted = Color(QrLibreColorValues.HeroMuted),
)

private val DarkPalette = QrLibrePalette(
    page = Color(QrLibreDarkColorValues.Page),
    card = Color(QrLibreDarkColorValues.Card),
    elevated = Color(QrLibreDarkColorValues.Elevated),
    divider = Color(QrLibreDarkColorValues.Divider),
    lime = Color(QrLibreDarkColorValues.Lime),
    onLime = Color(QrLibreDarkColorValues.OnLime),
    onLimeSoft = Color(QrLibreDarkColorValues.OnLimeSoft),
    green = Color(QrLibreDarkColorValues.Green),
    warning = Color(QrLibreDarkColorValues.Warning),
    danger = Color(QrLibreDarkColorValues.Danger),
    dangerText = Color(QrLibreDarkColorValues.DangerText),
    text = Color(QrLibreDarkColorValues.Text),
    muted = Color(QrLibreDarkColorValues.Muted),
    switchOff = Color(QrLibreDarkColorValues.SwitchOff),
    codeText = Color(QrLibreDarkColorValues.CodeText),
    limeSoft = Color(QrLibreDarkColorValues.LimeSoft),
    heroSurface = Color(QrLibreDarkColorValues.HeroSurface),
    heroInk = Color(QrLibreDarkColorValues.HeroInk),
    heroMuted = Color(QrLibreDarkColorValues.HeroMuted),
)

private val LocalQrLibrePalette = staticCompositionLocalOf { LightPalette }

/**
 * Palette tokens that follow the active theme. Every screen reads these names,
 * so one switch repaints the whole app without per-screen colour branches.
 */
internal object QrLibreColors {
    val Page: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.page
    val Card: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.card
    val Elevated: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.elevated
    val Divider: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.divider
    val Lime: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.lime
    val OnLime: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.onLime
    val OnLimeSoft: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.onLimeSoft
    val Green: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.green
    val Warning: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.warning
    val Danger: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.danger
    val DangerText: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.dangerText
    val Text: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.text
    val Muted: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.muted
    val SwitchOff: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.switchOff
    val CodeText: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.codeText
    val LimeSoft: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.limeSoft
    val HeroSurface: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.heroSurface
    val HeroInk: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.heroInk
    val HeroMuted: Color
        @Composable @ReadOnlyComposable get() = LocalQrLibrePalette.current.heroMuted
}

internal val GeistMonoFamily = FontFamily(
    Font(R.font.geist_mono_regular, FontWeight.Normal),
)

private val GeistFamily = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_bold, FontWeight.Bold),
)

internal val QrLibreLightColors = lightColorScheme(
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

internal val QrLibreDarkColors = darkColorScheme(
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

private val QrLibreTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 58.sp,
        letterSpacing = (-2).sp,
        fontFeatureSettings = "tnum",
    ),
    displayMedium = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum",
    ),
    displaySmall = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.1.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = GeistFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.2.sp,
    ),
)

private val QrLibreShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(percent = 50),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
)

/** Technical text: capture bodies, package names and other machine output. */
internal val MonoBody = TextStyle(
    fontFamily = GeistMonoFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp,
)

/** Page colour for the system bar scrim in the selected theme. */
internal fun qrLibreScrim(darkTheme: Boolean): Int =
    if (darkTheme) QrLibreDarkColorValues.Page.toInt() else QrLibreColorValues.Page.toInt()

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

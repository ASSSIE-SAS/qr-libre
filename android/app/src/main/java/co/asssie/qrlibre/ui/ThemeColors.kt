package co.asssie.qrlibre.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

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

internal val LightPalette =
    QrLibrePalette(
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

internal val DarkPalette =
    QrLibrePalette(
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

internal val LocalQrLibrePalette = staticCompositionLocalOf { LightPalette }

/**
 * Palette tokens that follow the active theme. Every screen reads these names,
 * so one switch repaints the whole app without per-screen colour branches.
 */
internal object QrLibreColors {
    val Page: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.page
    val Card: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.card
    val Elevated: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.elevated
    val Divider: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.divider
    val Lime: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.lime
    val OnLime: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.onLime
    val OnLimeSoft: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.onLimeSoft
    val Green: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.green
    val Warning: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.warning
    val Danger: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.danger
    val DangerText: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.dangerText
    val Text: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.text
    val Muted: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.muted
    val SwitchOff: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.switchOff
    val CodeText: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.codeText
    val LimeSoft: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.limeSoft
    val HeroSurface: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.heroSurface
    val HeroInk: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.heroInk
    val HeroMuted: Color
        @Composable @ReadOnlyComposable
        get() = LocalQrLibrePalette.current.heroMuted
}

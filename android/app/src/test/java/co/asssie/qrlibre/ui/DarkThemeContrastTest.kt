package co.asssie.qrlibre.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the accessibility contract of the dark palette before the theme switch
 * exposes it. Ratios are computed here so production ships only constants.
 */
class DarkThemeContrastTest {

    private val surfaces = listOf(
        "Page" to QrLibreDarkColorValues.Page,
        "Card" to QrLibreDarkColorValues.Card,
        "Elevated" to QrLibreDarkColorValues.Elevated,
    )

    @Test
    fun inkAndMutedPassOnDarkPageAndCard() {
        surfaces.forEach { (name, surface) ->
            assertContrast(
                label = "Text on $name",
                foreground = QrLibreDarkColorValues.Text,
                background = surface,
            )
            assertContrast(
                label = "Muted on $name",
                foreground = QrLibreDarkColorValues.Muted,
                background = surface,
            )
            assertContrast(
                label = "CodeText on $name",
                foreground = QrLibreDarkColorValues.CodeText,
                background = surface,
            )
        }
    }

    @Test
    fun visibleDangerAndSuccessTextMeetContrastOnEveryDarkSurface() {
        surfaces.forEach { (name, surface) ->
            assertContrast(
                label = "DangerText on $name",
                foreground = QrLibreDarkColorValues.DangerText,
                background = surface,
            )
            assertContrast(
                label = "Green on $name",
                foreground = QrLibreDarkColorValues.Green,
                background = surface,
            )
        }
    }

    @Test
    fun limeAccentPairsStayReadableInTheDarkPalette() {
        assertContrast(
            label = "OnLime on Lime",
            foreground = QrLibreDarkColorValues.OnLime,
            background = QrLibreDarkColorValues.Lime,
        )
        assertContrast(
            label = "OnLimeSoft on LimeSoft",
            foreground = QrLibreDarkColorValues.OnLimeSoft,
            background = QrLibreDarkColorValues.LimeSoft,
        )
        assertContrast(
            label = "HeroInk on HeroSurface",
            foreground = QrLibreDarkColorValues.HeroInk,
            background = QrLibreDarkColorValues.HeroSurface,
        )
        assertContrast(
            label = "HeroMuted on HeroSurface",
            foreground = QrLibreDarkColorValues.HeroMuted,
            background = QrLibreDarkColorValues.HeroSurface,
        )
    }

    @Test
    fun errorPairsMeetContrastInTheDarkScheme() {
        assertContrast(
            label = "onError on error",
            foreground = QrLibreDarkColors.onError.argbLong(),
            background = QrLibreDarkColors.error.argbLong(),
        )
        assertContrast(
            label = "onErrorContainer on errorContainer",
            foreground = QrLibreDarkColors.onErrorContainer.argbLong(),
            background = QrLibreDarkColors.errorContainer.argbLong(),
        )
    }

    @Test
    fun onboardingProgressSegmentsMeetNonTextContrastOnDarkPage() {
        val page = QrLibreDarkColorValues.Page
        listOf(
            "active" to QrLibreDarkColorValues.Green,
            "inactive" to QrLibreDarkColorValues.Muted,
        ).forEach { (label, color) ->
            val ratio = contrastRatio(color, page)
            assertTrue(
                "onboarding $label segment must be at least 3:1 on dark page, was " +
                    "${"%.2f".format(Locale.US, ratio)}:1",
                ratio >= 3.0,
            )
        }
    }

    @Test
    fun darkTokensMapToTheDarkScheme() {
        assertEquals(QrLibreDarkColorValues.Page, QrLibreDarkColors.background.argbLong())
        assertEquals(QrLibreDarkColorValues.Card, QrLibreDarkColors.surface.argbLong())
        assertEquals(QrLibreDarkColorValues.Text, QrLibreDarkColors.onSurface.argbLong())
        assertEquals(QrLibreDarkColorValues.Muted, QrLibreDarkColors.onSurfaceVariant.argbLong())
        assertEquals(QrLibreDarkColorValues.Lime, QrLibreDarkColors.primary.argbLong())
        assertEquals(QrLibreDarkColorValues.OnLime, QrLibreDarkColors.onPrimary.argbLong())
        assertEquals(QrLibreDarkColorValues.Divider, QrLibreDarkColors.outlineVariant.argbLong())
        assertEquals(QrLibreDarkColorValues.Danger, QrLibreDarkColors.error.argbLong())
        assertEquals(QrLibreDarkColorValues.OnLime, QrLibreDarkColors.onError.argbLong())
    }

    private fun assertContrast(label: String, foreground: Long, background: Long) {
        val ratio = contrastRatio(foreground, background)
        assertTrue(
            "$label must be at least 4.5:1, was ${"%.2f".format(Locale.US, ratio)}:1",
            ratio >= 4.5,
        )
    }
}

private fun Color.argbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

private fun contrastRatio(foreground: Long, background: Long): Double {
    val first = relativeLuminance(foreground)
    val second = relativeLuminance(background)
    return (max(first, second) + 0.05) / (min(first, second) + 0.05)
}

private fun relativeLuminance(argb: Long): Double {
    fun channel(shift: Int): Double {
        val value = ((argb shr shift) and 0xFF).toDouble() / 255.0
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }

    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

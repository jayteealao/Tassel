package xyz.graphitenerd.tassel

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.graphitenerd.tassel.ui.components.DarkTasselColors
import xyz.graphitenerd.tassel.ui.components.LightTasselColors
import xyz.graphitenerd.tassel.ui.components.TasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselDarkColorScheme
import xyz.graphitenerd.tassel.ui.theme.TasselLightColorScheme

/**
 * Every pair of colours the app draws one on the other is readable in both themes: text pairs
 * reach the WCAG AA ratio of 4.5, controls and large text reach 3.0.
 */
class ContrastTest {

    private class Pair(val name: String, val fg: Color, val bg: Color, val min: Double)

    private class Notices(val info: Color, val warning: Color, val success: Color, val error: Color)

    private val lightNotices =
        with(DesignTokens.ColorsLight) { Notices(info, warning, success, error) }
    private val darkNotices =
        with(DesignTokens.ColorsDark) { Notices(info, warning, success, error) }

    private fun ratio(fg: Color, bg: Color): Double {
        // A translucent colour is seen over what it is drawn on.
        val a = fg.compositeOver(bg).luminance().toDouble()
        val b = bg.luminance().toDouble()
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    private fun pairs(c: TasselColors, s: ColorScheme, n: Notices): List<Pair> {
        val list = mutableListOf<Pair>()
        fun text(name: String, fg: Color, bg: Color) = list.add(Pair(name, fg, bg, TEXT))
        fun control(name: String, fg: Color, bg: Color) = list.add(Pair(name, fg, bg, CONTROL))

        val grounds = listOf(
            "ground" to c.ground,
            "surface" to c.surface,
            "surfaceRaised" to c.surfaceRaised,
            "surfaceSunken" to c.surfaceSunken,
            "accentSoft" to c.accentSoft
        )
        for ((bgName, bg) in grounds) {
            text("text on $bgName", c.text, bg)
            text("textSecondary on $bgName", c.textSecondary, bg)
        }
        text("textOnAccent on accent", c.textOnAccent, c.accent)
        for ((bgName, bg) in grounds.take(4)) text("error on $bgName", c.error, bg)
        text("share status on surfaceRaised", c.success, c.surfaceRaised)

        text("onPrimary on primary", s.onPrimary, s.primary)
        text("onPrimaryContainer on primaryContainer", s.onPrimaryContainer, s.primaryContainer)
        text("onSecondary on secondary", s.onSecondary, s.secondary)
        text(
            "onSecondaryContainer on secondaryContainer",
            s.onSecondaryContainer,
            s.secondaryContainer
        )
        text("onTertiary on tertiary", s.onTertiary, s.tertiary)
        text("onTertiaryContainer on tertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer)
        text("onSurface on surface", s.onSurface, s.surface)
        text("onSurfaceVariant on surfaceVariant", s.onSurfaceVariant, s.surfaceVariant)
        text("onBackground on background", s.onBackground, s.background)
        text("onErrorContainer on errorContainer", s.onErrorContainer, s.errorContainer)
        text("onError on error", s.onError, s.error)
        text("inverseOnSurface on inverseSurface", s.inverseOnSurface, s.inverseSurface)
        text("onPrimaryFixed on primaryFixed", s.onPrimaryFixed, s.primaryFixed)
        text("onPrimaryFixedVariant on primaryFixedDim", s.onPrimaryFixedVariant, s.primaryFixedDim)
        text("onSecondaryFixed on secondaryFixed", s.onSecondaryFixed, s.secondaryFixed)
        text(
            "onSecondaryFixedVariant on secondaryFixedDim",
            s.onSecondaryFixedVariant,
            s.secondaryFixedDim
        )
        text("onTertiaryFixed on tertiaryFixed", s.onTertiaryFixed, s.tertiaryFixed)
        text(
            "onTertiaryFixedVariant on tertiaryFixedDim",
            s.onTertiaryFixedVariant,
            s.tertiaryFixedDim
        )

        for ((bgName, bg) in grounds.take(3)) {
            control("border on $bgName", c.border, bg)
            control("focus on $bgName", c.focus, bg)
            control("accent on $bgName", c.accent, bg)
        }
        control("info on surfaceRaised", n.info, c.surfaceRaised)
        control("warning on surfaceRaised", n.warning, c.surfaceRaised)
        control("success on surfaceRaised", n.success, c.surfaceRaised)
        control("error notice on surfaceRaised", n.error, c.surfaceRaised)
        return list
    }

    private fun failures(theme: String, list: List<Pair>): List<String> = list
        .map { it to ratio(it.fg, it.bg) }
        .filter { (pair, r) -> r < pair.min }
        .map { (pair, r) -> "$theme: ${pair.name} is %.2f, needs %.1f".format(r, pair.min) }

    @Test
    fun lightPairsAreReadable() {
        val bad = failures("light", pairs(LightTasselColors, TasselLightColorScheme, lightNotices))
        assertTrue("Pairs below their contrast floor:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun darkPairsAreReadable() {
        val bad = failures("dark", pairs(DarkTasselColors, TasselDarkColorScheme, darkNotices))
        assertTrue("Pairs below their contrast floor:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /**
     * The hairline is a divider and the shadow sits behind a control whose own border already
     * reaches 3.0: neither marks a control's edge alone, so their contrast is reported, not gated.
     * The dark shadow is the approved token, a soft lift on the dark ground rather than an edge.
     */
    @Test
    fun hairlineAndShadowContrastIsReported() {
        for ((theme, c) in listOf("light" to LightTasselColors, "dark" to DarkTasselColors)) {
            println("$theme: hairline on ground is %.2f".format(ratio(c.hairline, c.ground)))
            println("$theme: shadow on ground is %.2f".format(ratio(c.shadow, c.ground)))
        }
    }

    private companion object {
        const val TEXT = 4.5
        const val CONTROL = 3.0
    }
}

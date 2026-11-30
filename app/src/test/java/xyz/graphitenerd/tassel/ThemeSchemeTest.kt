package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.material.Colors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselDarkColorScheme
import xyz.graphitenerd.tassel.ui.theme.TasselDarkColors
import xyz.graphitenerd.tassel.ui.theme.TasselLightColorScheme
import xyz.graphitenerd.tassel.ui.theme.TasselLightColors

/**
 * The shipped schemes are the approved token values, role by role, and no surface or container
 * role falls back to the stock Material 3 baseline.
 */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ThemeSchemeTest {

    /** One theme's token values, read straight from the generated token file. */
    private class Tokens(
        val ground: Color,
        val surface: Color,
        val surfaceRaised: Color,
        val surfaceSunken: Color,
        val text: Color,
        val textSecondary: Color,
        val textOnAccent: Color,
        val accent: Color,
        val accentSoft: Color,
        val border: Color,
        val hairline: Color,
        val error: Color,
        val scrim: Color
    )

    private val light = with(DesignTokens.ColorsLight) {
        Tokens(
            ground, surface, surfaceRaised, surfaceSunken, text, textSecondary, textOnAccent,
            accent, accentSoft, border, hairline, error, scrim
        )
    }
    private val dark = with(DesignTokens.ColorsDark) {
        Tokens(
            ground, surface, surfaceRaised, surfaceSunken, text, textSecondary, textOnAccent,
            accent, accentSoft, border, hairline, error, scrim
        )
    }

    /** The approved value of every role of the scheme (the role table of the theme). */
    private fun expected(t: Tokens): Map<String, Color> = mapOf(
        "primary" to t.accent, "onPrimary" to t.textOnAccent,
        "primaryContainer" to t.accentSoft, "onPrimaryContainer" to t.text,
        "inversePrimary" to t.ground,
        "secondary" to t.accent, "onSecondary" to t.textOnAccent,
        "secondaryContainer" to t.accentSoft, "onSecondaryContainer" to t.text,
        "tertiary" to t.accent, "onTertiary" to t.textOnAccent,
        "tertiaryContainer" to t.accentSoft, "onTertiaryContainer" to t.text,
        "background" to t.ground, "onBackground" to t.text,
        "surface" to t.surface, "onSurface" to t.text,
        "surfaceVariant" to t.surfaceSunken, "onSurfaceVariant" to t.textSecondary,
        "surfaceTint" to t.surface,
        "inverseSurface" to t.text, "inverseOnSurface" to t.ground,
        "error" to t.error, "onError" to t.textOnAccent,
        "errorContainer" to t.surfaceSunken, "onErrorContainer" to t.error,
        "outline" to t.border, "outlineVariant" to t.hairline,
        "scrim" to t.scrim,
        "surfaceBright" to t.surfaceRaised, "surfaceContainer" to t.surfaceRaised,
        "surfaceContainerHigh" to t.surfaceRaised, "surfaceContainerHighest" to t.surfaceSunken,
        "surfaceContainerLow" to t.surface, "surfaceContainerLowest" to t.ground,
        "surfaceDim" to t.surfaceSunken,
        "primaryFixed" to t.accent, "primaryFixedDim" to t.accent,
        "onPrimaryFixed" to t.textOnAccent, "onPrimaryFixedVariant" to t.textOnAccent,
        "secondaryFixed" to t.accent, "secondaryFixedDim" to t.accent,
        "onSecondaryFixed" to t.textOnAccent, "onSecondaryFixedVariant" to t.textOnAccent,
        "tertiaryFixed" to t.accent, "tertiaryFixedDim" to t.accent,
        "onTertiaryFixed" to t.textOnAccent, "onTertiaryFixedVariant" to t.textOnAccent
    )

    private fun ColorScheme.roles(): Map<String, Color> = mapOf(
        "primary" to primary, "onPrimary" to onPrimary,
        "primaryContainer" to primaryContainer, "onPrimaryContainer" to onPrimaryContainer,
        "inversePrimary" to inversePrimary,
        "secondary" to secondary, "onSecondary" to onSecondary,
        "secondaryContainer" to secondaryContainer, "onSecondaryContainer" to onSecondaryContainer,
        "tertiary" to tertiary, "onTertiary" to onTertiary,
        "tertiaryContainer" to tertiaryContainer, "onTertiaryContainer" to onTertiaryContainer,
        "background" to background, "onBackground" to onBackground,
        "surface" to surface, "onSurface" to onSurface,
        "surfaceVariant" to surfaceVariant, "onSurfaceVariant" to onSurfaceVariant,
        "surfaceTint" to surfaceTint,
        "inverseSurface" to inverseSurface, "inverseOnSurface" to inverseOnSurface,
        "error" to error, "onError" to onError,
        "errorContainer" to errorContainer, "onErrorContainer" to onErrorContainer,
        "outline" to outline, "outlineVariant" to outlineVariant,
        "scrim" to scrim,
        "surfaceBright" to surfaceBright, "surfaceContainer" to surfaceContainer,
        "surfaceContainerHigh" to surfaceContainerHigh,
        "surfaceContainerHighest" to surfaceContainerHighest,
        "surfaceContainerLow" to surfaceContainerLow,
        "surfaceContainerLowest" to surfaceContainerLowest,
        "surfaceDim" to surfaceDim,
        "primaryFixed" to primaryFixed, "primaryFixedDim" to primaryFixedDim,
        "onPrimaryFixed" to onPrimaryFixed, "onPrimaryFixedVariant" to onPrimaryFixedVariant,
        "secondaryFixed" to secondaryFixed, "secondaryFixedDim" to secondaryFixedDim,
        "onSecondaryFixed" to onSecondaryFixed,
        "onSecondaryFixedVariant" to onSecondaryFixedVariant,
        "tertiaryFixed" to tertiaryFixed, "tertiaryFixedDim" to tertiaryFixedDim,
        "onTertiaryFixed" to onTertiaryFixed, "onTertiaryFixedVariant" to onTertiaryFixedVariant
    )

    /** Surface and container roles: none may equal the stock baseline. */
    private fun isSurfaceOrContainer(role: String) =
        role == "background" || role == "inverseSurface" || role.startsWith("surface") ||
            ("Container" in role && !role.startsWith("on"))

    /**
     * Roles whose approved value happens to equal the baseline. The light ground is pure white, as
     * the person approved, and the baseline's lowest container is white too; the role-by-role
     * check already pins it to the token.
     */
    private val allowedBaselineMatches = setOf("light.surfaceContainerLowest")

    private fun checkScheme(
        name: String,
        scheme: ColorScheme,
        tokens: Tokens,
        baseline: ColorScheme
    ) {
        val actual = scheme.roles()
        val want = expected(tokens)
        assertEquals("every role of the scheme is listed", actual.keys, want.keys)
        val wrong = want.filter { (role, color) -> actual[role] != color }
            .map { (role, color) -> "$name.$role is ${actual[role]}, want $color" }
        assertTrue("Roles off their token:\n" + wrong.joinToString("\n"), wrong.isEmpty())

        val stock = baseline.roles()
        val generated = actual.filter { (role, color) ->
            isSurfaceOrContainer(role) && color == stock[role] &&
                "$name.$role" !in allowedBaselineMatches
        }.keys
        assertTrue("Roles still on the stock baseline in $name: $generated", generated.isEmpty())
    }

    @Test
    fun lightSchemeIsTheApprovedTokens() =
        checkScheme("light", TasselLightColorScheme, light, lightColorScheme())

    @Test
    fun darkSchemeIsTheApprovedTokens() =
        checkScheme("dark", TasselDarkColorScheme, dark, darkColorScheme())

    @Test
    fun materialTwoColoursAreTheTokens() {
        fun check(colors: Colors, t: Tokens, isLight: Boolean) {
            assertEquals(t.accent, colors.primary)
            assertEquals(t.accent, colors.primaryVariant)
            assertEquals(t.accent, colors.secondary)
            assertEquals(t.accent, colors.secondaryVariant)
            assertEquals(t.ground, colors.background)
            assertEquals(t.surface, colors.surface)
            assertEquals(t.error, colors.error)
            assertEquals(t.textOnAccent, colors.onPrimary)
            assertEquals(t.textOnAccent, colors.onSecondary)
            assertEquals(t.text, colors.onBackground)
            assertEquals(t.text, colors.onSurface)
            assertEquals(t.textOnAccent, colors.onError)
            assertEquals(isLight, colors.isLight)
        }
        check(TasselLightColors, light, isLight = true)
        check(TasselDarkColors, dark, isLight = false)
    }

    @Test
    fun windowGroundIsTheLightGround() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(light.ground, Color(ContextCompat.getColor(context, R.color.ground)))
    }

    @Test
    @Config(qualifiers = "night")
    fun windowGroundIsTheDarkGroundAtNight() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(dark.ground, Color(ContextCompat.getColor(context, R.color.ground)))
    }
}

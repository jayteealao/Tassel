package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Raised Material 3 surfaces keep their token colour at any elevation, in both themes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.S])
class ElevationOverlayTest {

    @get:Rule
    val compose = createComposeRule()

    private fun schemeIn(dark: Boolean): ColorScheme {
        var scheme: ColorScheme? = null
        compose.setContent {
            TasselTheme(darkTheme = dark) { scheme = MaterialTheme.colorScheme }
        }
        compose.waitForIdle()
        return checkNotNull(scheme)
    }

    private fun assertSameColour(expected: Color, actual: Color, what: String) {
        val channels = listOf(
            expected.red to actual.red,
            expected.green to actual.green,
            expected.blue to actual.blue,
            expected.alpha to actual.alpha
        )
        assertTrue(
            "$what: expected $expected, got $actual",
            channels.all { (e, a) -> abs(e - a) <= 1f / 255f }
        )
    }

    private fun assertNoOverlay(dark: Boolean) {
        val scheme = schemeIn(dark)
        for (elevation in listOf(1, 3, 6, 8, 12)) {
            assertSameColour(
                scheme.surface,
                scheme.surfaceColorAtElevation(elevation.dp),
                "surface at $elevation dp (dark = $dark)"
            )
        }
    }

    @Test
    fun darkThemeHasNoElevationOverlay() = assertNoOverlay(dark = true)

    @Test
    fun lightThemeHasNoElevationOverlay() = assertNoOverlay(dark = false)
}

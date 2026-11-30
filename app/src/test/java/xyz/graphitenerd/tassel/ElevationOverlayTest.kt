package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.material.ElevationOverlay
import androidx.compose.material.LocalElevationOverlay
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Material 2 surfaces keep their token colour at any elevation, in both themes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.S])
class ElevationOverlayTest {

    @get:Rule
    val compose = createComposeRule()

    private fun overlayIn(dark: Boolean): ElevationOverlay? {
        var overlay: ElevationOverlay? = null
        var read = false
        compose.setContent {
            TasselTheme(darkTheme = dark) {
                overlay = LocalElevationOverlay.current
                read = true
            }
        }
        compose.waitForIdle()
        check(read)
        return overlay
    }

    @Test
    fun darkThemeHasNoElevationOverlay() {
        assertNull(overlayIn(dark = true))
    }

    @Test
    fun lightThemeHasNoElevationOverlay() {
        assertNull(overlayIn(dark = false))
    }
}

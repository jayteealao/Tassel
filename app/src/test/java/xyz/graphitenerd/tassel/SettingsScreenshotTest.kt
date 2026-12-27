package xyz.graphitenerd.tassel

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.screens.settings.SettingsAccount
import xyz.graphitenerd.tassel.screens.settings.SettingsContent
import xyz.graphitenerd.tassel.screens.settings.SettingsUiState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Settings as the person sees it, in both themes, against the recorded goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class SettingsScreenshotTest {

    private fun state(choice: ThemeChoice) = SettingsUiState(
        themeChoice = choice,
        account = SettingsAccount.SignedIn("reader@example.com"),
        version = "1.0"
    )

    @Test
    fun settingsLight() {
        captureRoboImage("src/test/screenshots/settings_light.png") {
            TasselTheme(darkTheme = false) {
                SettingsContent(state(ThemeChoice.SYSTEM), {}, {}, {}, {})
            }
        }
    }

    @Test
    fun settingsSignedOutLight() {
        captureRoboImage("src/test/screenshots/settings_signed_out_light.png") {
            TasselTheme(darkTheme = false) {
                val signedOut = state(ThemeChoice.SYSTEM).copy(account = SettingsAccount.SignedOut)
                SettingsContent(signedOut, {}, {}, {}, {})
            }
        }
    }

    @Test
    fun settingsDark() {
        captureRoboImage("src/test/screenshots/settings_dark.png") {
            TasselTheme(darkTheme = true) {
                SettingsContent(state(ThemeChoice.DARK), {}, {}, {}, {})
            }
        }
    }
}

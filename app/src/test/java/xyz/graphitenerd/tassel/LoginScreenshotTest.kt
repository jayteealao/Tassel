package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.screens.login.LoginContent
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.screens.login.LoginUiState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The sign-in screen in its states and both themes, against the recorded goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class LoginScreenshotTest {

    private fun capture(
        name: String,
        phase: LoginPhase,
        dark: Boolean = false,
        fontScale: Float = 1f
    ) {
        captureRoboImage("src/test/screenshots/$name.png") {
            Scaled(fontScale) {
                TasselTheme(darkTheme = dark) {
                    LoginContent(LoginUiState(phase), {}, {})
                }
            }
        }
    }

    @Composable
    private fun Scaled(fontScale: Float, content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale),
            content = content
        )
    }

    @Test
    fun loginLight() = capture("login_light", LoginPhase.Ready)

    @Test
    fun loginDark() = capture("login_dark", LoginPhase.Ready, dark = true)

    @Test
    fun loginNoAccountLight() = capture("login_no_account_light", LoginPhase.NoAccount)

    @Test
    fun loginSigningInLight() = capture("login_signing_in_light", LoginPhase.SigningIn)

    @Test
    fun loginErrorLight() = capture("login_error_light", LoginPhase.Cancelled)

    @Test
    fun loginErrorDark() = capture("login_error_dark", LoginPhase.Cancelled, dark = true)

    /** The largest text the platform offers: the block scrolls and nothing is cut. */
    @Test
    fun loginWorstLight() = capture("login_worst_light", LoginPhase.Ready, fontScale = 2f)
}

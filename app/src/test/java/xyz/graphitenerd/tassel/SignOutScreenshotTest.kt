package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.screens.SignOutCard
import xyz.graphitenerd.tassel.screens.SignOutUiState
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** The card of the sign-out dialog over the scrim, against the recorded goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class SignOutScreenshotTest {

    private fun capture(
        name: String,
        state: SignOutUiState,
        dark: Boolean = false,
        fontScale: Float = 1f
    ) {
        captureRoboImage("src/test/screenshots/$name.png") {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                TasselTheme(darkTheme = dark) {
                    val colors = tasselColors()
                    Box(
                        Modifier.fillMaxSize().background(colors.ground).background(colors.scrim)
                            .padding(DesignTokens.Space.gutter),
                        contentAlignment = Alignment.Center
                    ) {
                        SignOutCard(state, {}, {})
                    }
                }
            }
        }
    }

    @Test
    fun signOutQuestionLight() =
        capture("sign_out_question_light", SignOutUiState.Question(Unsent(setOf(1, 2, 3))))

    @Test
    fun signOutQuestionDark() = capture(
        "sign_out_question_dark",
        SignOutUiState.Question(Unsent(setOf(1), setOf(2), deletes = true)),
        dark = true
    )

    @Test
    fun signOutWorkingLight() = capture("sign_out_working_light", SignOutUiState.Working)

    /** The longest words at the largest text: the card scrolls and nothing is cut. */
    @Test
    fun otherAccountWorstLight() = capture(
        "sign_out_other_account_worst_light",
        SignOutUiState.Question(Unsent(setOf(1, 2), setOf(3)), otherAccount = true),
        fontScale = 2f
    )

    /** After an update that nothing was sent since: the longest words, dark, at the largest text. */
    @Test
    fun otherAccountAfterUpdateWorstDark() = capture(
        "sign_out_after_update_worst_dark",
        SignOutUiState.Question(
            Unsent(setOf(1, 2, 3), setOf(4), false, setOf(1, 2), setOf(4)),
            otherAccount = true
        ),
        dark = true,
        fontScale = 2f
    )

    @Test
    fun otherAccountAfterUpdateLight() = capture(
        "sign_out_after_update_light",
        SignOutUiState.Question(
            Unsent(setOf(1, 2), setOf(4), false, setOf(1, 2), setOf(4)),
            otherAccount = true
        )
    )
}

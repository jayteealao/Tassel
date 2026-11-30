package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.screens.share.PreviewPhase
import xyz.graphitenerd.tassel.screens.share.SharePhase
import xyz.graphitenerd.tassel.screens.share.ShareSheetContent
import xyz.graphitenerd.tassel.screens.share.ShareUiState
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The share card over the app it was shared from, in each state, against the recorded goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class ShareSheetScreenshotTest {

    private val saved = ShareUiState(
        phase = SharePhase.Saved,
        link = "https://ardia.dev/",
        preview = PreviewPhase.Ready,
        title = "Ardia · a free Arc alternative for Mac, built on Chromium",
        host = "ardia.dev"
    )
    private val loading = saved.copy(preview = PreviewPhase.Loading, title = null)
    private val failed = saved.copy(preview = PreviewPhase.Unavailable, title = null)
    private val noLink = ShareUiState(phase = SharePhase.NoLink, sharedText = "check this out later")
    private val worst = saved.copy(
        title = "GitHub - SmartToolFactory/Compose-Colorful-Sliders: 🚀🌈 😍 Colorful Sliders " +
            "written with Jetpack Compose that enliven default sliders with track and thumb " +
            "dimensions, and gradient colors, borders, labels on top or at the bottom move with " +
            "thumb and ColorfulIconSlider that can display emoji or any Composable as thumb",
        host = "https://booking.qatarairways.com/nsp/views/showBooking.action?widget=QR" +
            "&searchType=F&addTaxToFare=Y&minPurTime=0&selLang=en&tripType=R&fromStation=MAN" +
            "&toStation=LOS&departing=2025-04-01&returning=2025-04-07&bookingClass=E&adults=1" +
            "&children=0&infants=0&ofw=0&teenager=0&flexibleDate=true&allowRedemption=N"
    )

    /** The card over a sunken ground that stands in for the app the link came from. */
    @Composable
    private fun Shared(state: ShareUiState) {
        Box(Modifier.fillMaxSize().background(tasselColors().surfaceSunken)) {
            ShareSheetContent(
                state = state,
                onChangeFolder = {},
                onUndo = {},
                onClose = {},
                onRetry = {}
            )
        }
    }

    private fun capture(name: String, state: ShareUiState, dark: Boolean) {
        captureRoboImage("src/test/screenshots/$name.png") {
            TasselTheme(darkTheme = dark) { Shared(state) }
        }
    }

    @Test
    fun savedLight() = capture("share_sheet_saved_light", saved, dark = false)

    @Test
    fun savedDark() = capture("share_sheet_saved_dark", saved, dark = true)

    @Test
    fun loadingLight() = capture("share_sheet_loading_light", loading, dark = false)

    @Test
    fun loadingDark() = capture("share_sheet_loading_dark", loading, dark = true)

    @Test
    fun failedLight() = capture("share_sheet_failed_light", failed, dark = false)

    @Test
    fun failedDark() = capture("share_sheet_failed_dark", failed, dark = true)

    @Test
    fun noLinkLight() = capture("share_sheet_no_link_light", noLink, dark = false)

    @Test
    fun worstLight() = capture("share_sheet_worst_light", worst, dark = false)
}

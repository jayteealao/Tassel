package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.screens.share.PreviewPhase
import xyz.graphitenerd.tassel.screens.share.ShareCopy
import xyz.graphitenerd.tassel.screens.share.SharePhase
import xyz.graphitenerd.tassel.screens.share.ShareSheetContent
import xyz.graphitenerd.tassel.screens.share.ShareSheetHost
import xyz.graphitenerd.tassel.screens.share.ShareUiState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The share card in each state: what it says, what it names, when it closes, and that it is still. */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ShareSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val ardiaTitle = "Ardia · a free Arc alternative for Mac, built on Chromium"

    private val ready = ShareUiState(
        phase = SharePhase.Saved,
        link = "https://ardia.dev/",
        preview = PreviewPhase.Ready,
        title = ardiaTitle,
        host = "ardia.dev"
    )
    private val loading = ready.copy(preview = PreviewPhase.Loading, title = null)
    private val unavailable = ready.copy(preview = PreviewPhase.Unavailable, title = null)
    private val noLink = ShareUiState(phase = SharePhase.NoLink, sharedText = "check this out later")
    private val saveFailed = ShareUiState(phase = SharePhase.SaveFailed, link = "https://ardia.dev/")

    private var changes = 0
    private var undos = 0
    private var closes = 0
    private var retries = 0
    private var idles = 0

    private val shown = mutableStateOf<ShareUiState?>(null)
    private var fontScale by mutableFloatStateOf(1f)

    /** Shows [state]; a second call in a test changes what is shown, as a new state would. */
    private fun show(state: ShareUiState, fontScale: Float = 1f) {
        this.fontScale = fontScale
        val first = shown.value == null
        shown.value = state
        if (!first) {
            compose.waitForIdle()
            return
        }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, this.fontScale)) {
                TasselTheme(darkTheme = false) {
                    ShareSheetContent(
                        state = shown.value ?: return@TasselTheme,
                        onChangeFolder = { changes++ },
                        onUndo = { undos++ },
                        onClose = { closes++ },
                        onRetry = { retries++ }
                    )
                }
            }
        }
    }

    private fun host(state: ShareUiState, sheetVisible: Boolean = false) {
        compose.setContent {
            TasselTheme(darkTheme = false) {
                ShareSheetHost(
                    state = state,
                    sheetVisible = sheetVisible,
                    idleCloseMillis = IDLE,
                    onIdle = { idles++ },
                    onChangeFolder = {},
                    onUndo = {},
                    onClose = {},
                    onRetry = {}
                )
            }
        }
    }

    @Test
    fun saved_card_names_the_folder_the_page_and_both_actions() {
        show(ready)

        compose.onNodeWithText("Saved to Home").assertIsDisplayed()
        compose.onNodeWithText(ardiaTitle).assertIsDisplayed()
        compose.onNodeWithText("ardia.dev").assertIsDisplayed()
        compose.onNodeWithText(ShareCopy.CHANGE_FOLDER).performClick()
        compose.onNodeWithText(ShareCopy.UNDO).performClick()
        assertEquals(1, changes)
        assertEquals(1, undos)
        compose.onNodeWithText(ShareCopy.CLOSE).assertDoesNotExist()
    }

    @Test
    fun loading_shows_the_placeholder_and_the_full_link_and_no_made_up_bookmark() {
        show(loading)

        compose.onNodeWithText("Saved to Home").assertIsDisplayed()
        compose.onNodeWithContentDescription(ShareCopy.LOADING_PREVIEW).assertExists()
        compose.onNodeWithText("https://ardia.dev/").assertIsDisplayed()
        assertTrue(
            compose.onAllNodesWithText("developer.android.com", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun a_failed_preview_still_says_saved() {
        show(unavailable)

        compose.onNodeWithText("Saved to Home").assertIsDisplayed()
        compose.onNodeWithText(ShareCopy.PREVIEW_UNAVAILABLE).assertIsDisplayed()
        compose.onNodeWithText("https://ardia.dev/").assertIsDisplayed()
    }

    @Test
    fun no_link_says_not_saved_quotes_the_text_and_offers_close() {
        show(noLink)

        compose.onNodeWithText(ShareCopy.NOT_SAVED).assertIsDisplayed()
        compose.onNodeWithText("No link found in what was shared.").assertIsDisplayed()
        compose.onNodeWithText("Shared text: “check this out later”").assertIsDisplayed()
        compose.onNodeWithText(ShareCopy.UNDO).assertDoesNotExist()
        compose.onNodeWithText(ShareCopy.CLOSE).performClick()
        assertEquals(1, closes)
    }

    @Test
    fun a_failed_save_offers_try_again() {
        show(saveFailed)

        compose.onNodeWithText(ShareCopy.NOT_SAVED).assertIsDisplayed()
        compose.onNodeWithText(ShareCopy.SAVE_FAILED).assertIsDisplayed()
        compose.onNodeWithText(ShareCopy.TRY_AGAIN).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun a_saved_status_is_announced_politely() {
        show(ready)
        compose.onNode(
            hasText("Saved to Home") and
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        ).assertExists()
    }

    @Test
    fun a_not_saved_status_is_announced_at_once() {
        show(noLink)
        compose.onNode(
            hasText(ShareCopy.NOT_SAVED) and
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive)
        ).assertExists()
    }

    @Test
    fun every_button_keeps_a_48dp_target_at_double_font_size() {
        show(ready, fontScale = 2f)

        val buttons = compose.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        ).fetchSemanticsNodes()
        assertEquals(2, buttons.size)
        buttons.forEach { node ->
            val height = with(compose.density) { node.touchBoundsInRoot.height.toDp() }
            val width = with(compose.density) { node.touchBoundsInRoot.width.toDp() }
            assertTrue("button height $height", height >= 48.dp)
            assertTrue("button width $width", width >= 48.dp)
        }
    }

    @Test
    fun the_longest_title_and_link_are_shown_whole() {
        val title = "GitHub - SmartToolFactory/Compose-Colorful-Sliders: 🚀🌈 😍 Colorful Sliders " +
            "written with Jetpack Compose that enliven default sliders with track and thumb " +
            "dimensions, and gradient colors, borders, labels on top or at the bottom move with " +
            "thumb and ColorfulIconSlider that can display emoji or any Composable as thumb"
        val link = "https://booking.qatarairways.com/nsp/views/showBooking.action?widget=QR" +
            "&searchType=F&addTaxToFare=Y&minPurTime=0&selLang=en&tripType=R&fromStation=MAN" +
            "&toStation=LOS&departing=2025-04-01&returning=2025-04-07&bookingClass=E&adults=1" +
            "&children=0&infants=0&ofw=0&teenager=0&flexibleDate=true&allowRedemption=N"
        show(ready.copy(title = title, link = link, host = link), fontScale = 2f)
        assertWhole(title)
        assertWhole(link)
    }

    /** [text] is laid out in full: no ellipsis, no line cut off. */
    private fun assertWhole(text: String) {
        val node = compose.onNodeWithText(text, useUnmergedTree = true)
        node.assertTextEquals(text)
        val layouts = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        assertTrue("$text overflows", !layout.hasVisualOverflow)
        assertTrue("$text is cut short", !layout.isLineEllipsized(layout.lineCount - 1))
    }

    @Test
    fun a_tap_on_the_scrim_closes_and_a_tap_on_the_card_does_not() {
        show(ready)

        compose.onNodeWithText(ardiaTitle).performClick()
        assertEquals(0, closes)

        compose.onRoot().performTouchInput { click(Offset(width / 2f, 1f)) }
        assertEquals(1, closes)
    }

    @Test
    fun a_settled_card_closes_after_the_pause_and_a_touch_starts_it_again() {
        compose.mainClock.autoAdvance = false
        host(ready)
        compose.mainClock.advanceTimeByFrame()

        compose.mainClock.advanceTimeBy(IDLE - MARGIN)
        assertEquals(0, idles)

        compose.onNodeWithText(ardiaTitle).performTouchInput {
            down(center)
            up()
        }
        // The touch counts in the global snapshot. A device's next frame tells the recomposer about
        // it; with the test clock paused nothing else does it reliably, so the test sends it.
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(IDLE - MARGIN)
        assertEquals(0, idles)

        compose.mainClock.advanceTimeBy(2 * MARGIN)
        assertEquals(1, idles)
    }

    @Test
    fun an_open_folder_sheet_holds_the_pause() {
        compose.mainClock.autoAdvance = false
        host(ready, sheetVisible = true)

        compose.mainClock.advanceTimeBy(3 * IDLE)
        assertEquals(0, idles)
    }

    @Test
    fun a_loading_card_never_closes_by_itself() {
        compose.mainClock.autoAdvance = false
        host(loading)

        compose.mainClock.advanceTimeBy(3 * IDLE)
        assertEquals(0, idles)
    }

    @Test
    fun a_card_with_no_link_closes_once_after_the_pause() {
        compose.mainClock.autoAdvance = false
        host(noLink)
        compose.mainClock.advanceTimeByFrame()

        compose.mainClock.advanceTimeBy(IDLE + MARGIN)
        compose.mainClock.advanceTimeBy(3 * IDLE)
        assertEquals(1, idles)
    }

    @Test
    fun a_failed_save_closes_once_after_the_pause() {
        compose.mainClock.autoAdvance = false
        host(saveFailed)
        compose.mainClock.advanceTimeByFrame()

        compose.mainClock.advanceTimeBy(IDLE + MARGIN)
        compose.mainClock.advanceTimeBy(3 * IDLE)
        assertEquals(1, idles)
    }

    @Test
    fun the_loading_card_is_still() {
        // An endless animation would keep the clock busy and never let the test go idle.
        host(loading)
        compose.waitForIdle()
        compose.onNodeWithContentDescription(ShareCopy.LOADING_PREVIEW).assertExists()
    }

    private companion object {
        const val IDLE = 6_000L

        /**
         * Slack for frames and injected touches. After the touch the clock passes the old deadline
         * by far more than this, so a pause that did not start again would still be caught.
         */
        const val MARGIN = 1_000L
    }
}

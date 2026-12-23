package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.rowSwipeActions
import xyz.graphitenerd.tassel.ui.swipeThreshold
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** A row swiped past three quarters of its width edits or deletes; a shorter swipe does nothing. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class SwipeBoxTest {

    @get:Rule
    val compose = createComposeRule()

    private val bookmark = Bookmark(id = 7, rawUrl = "https://ardia.dev/", title = "Ardia")
    private var edits = 0
    private var deletes = 0

    @Composable
    private fun Row(
        enabled: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
        withActions: Boolean = true
    ) {
        val onEdit: () -> Unit = { edits++ }
        val onDelete: () -> Unit = { deletes++ }
        TasselTheme(darkTheme = false) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Box(Modifier.width(360.dp)) {
                    SwipeBox(
                        modifier = Modifier.testTag("swipe"),
                        onDelete = onDelete,
                        onEdit = onEdit,
                        enabled = enabled
                    ) {
                        BookmarkCard(
                            bookmark = bookmark,
                            accessibilityActions =
                                if (withActions) rowSwipeActions(onEdit, onDelete) else emptyList()
                        )
                    }
                }
            }
        }
    }

    /**
     * A slow drag of [fraction] of the row's width (negative is to the left), held still before
     * letting go, so where the row is decides, not how fast it moved.
     */
    private fun drag(fraction: Float) {
        compose.onNodeWithTag("swipe").performTouchInput {
            val distance = width * fraction
            down(center)
            repeat(STEPS) { moveBy(Offset(distance / STEPS, 0f), delayMillis = DRAG_MS / STEPS) }
            moveBy(Offset.Zero, delayMillis = HOLD_MS)
            up()
        }
        compose.waitForIdle()
    }

    private fun titleLeft() = compose.onNodeWithText("Ardia").getUnclippedBoundsInRoot().left

    @Test
    fun theThresholdIsThreeQuartersOfTheWidth() {
        assertEquals(750f, swipeThreshold(1000f))
        assertEquals(270f, swipeThreshold(360f))
    }

    @Test
    fun aShortSwipeSnapsBackAndDoesNothing() {
        compose.setContent { Row() }
        val before = titleLeft()

        drag(0.4f)

        assertEquals(0, edits)
        assertEquals(0, deletes)
        assertEquals(before, titleLeft())
    }

    @Test
    fun aSwipeRightPastTheThresholdEdits() {
        compose.setContent { Row() }
        val before = titleLeft()

        drag(0.85f)

        assertEquals(1, edits)
        assertEquals(0, deletes)
        // The row comes back for the list to keep.
        assertEquals(before, titleLeft())
    }

    @Test
    fun aSwipeLeftPastTheThresholdDeletes() {
        compose.setContent { Row() }

        drag(-0.85f)

        assertEquals(1, deletes)
        assertEquals(0, edits)
    }

    @Test
    fun rightToLeftMirrorsTheDirections() {
        compose.setContent { Row(direction = LayoutDirection.Rtl) }

        // Start to end runs leftwards in a right-to-left language.
        drag(-0.85f)

        assertEquals(1, edits)
        assertEquals(0, deletes)
    }

    @Test
    fun aDisabledRowDoesNotSwipe() {
        compose.setContent { Row(enabled = false) }

        drag(0.85f)
        drag(-0.85f)

        assertEquals(0, edits)
        assertEquals(0, deletes)
    }

    @Test
    fun theRowOffersEditAndDeleteToAccessibilityServices() {
        compose.setContent { Row() }
        val actions = compose.onNodeWithText("Ardia").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(listOf("Edit", "Delete"), actions.map { it.label })

        compose.runOnIdle { actions.first { it.label == "Edit" }.action() }
        assertEquals(1, edits)
        compose.runOnIdle { actions.first { it.label == "Delete" }.action() }
        assertEquals(1, deletes)
    }

    @Test
    fun aRowWithoutActionsOffersNone() {
        compose.setContent { Row(withActions = false) }
        val config = compose.onNodeWithText("Ardia").fetchSemanticsNode().config
        assertNull(config.getOrNull(SemanticsActions.CustomActions))
    }

    private companion object {
        const val STEPS = 20
        const val DRAG_MS = 2_000L
        const val HOLD_MS = 300L
    }
}

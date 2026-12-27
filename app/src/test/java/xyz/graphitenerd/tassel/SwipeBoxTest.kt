package xyz.graphitenerd.tassel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.sign
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.rowSwipeActions
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** A row swiped past three quarters of its width edits or deletes; a shorter swipe does nothing, however fast. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipeBoxTest {

    @get:Rule
    val compose = createComposeRule()

    private val bookmark = Bookmark(id = 7, rawUrl = "https://ardia.dev/", title = "Ardia")
    private var edits = 0
    private var deletes = 0

    @Composable
    private fun Row(
        enabled: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr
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
                            accessibilityActions = rowSwipeActions(onEdit, onDelete)
                        )
                    }
                }
            }
        }
    }

    private fun drag(fraction: Float, hold: Boolean = true) =
        compose.slowSwipe(compose.onNodeWithTag("swipe"), fraction, hold)

    private fun titleLeft() = compose.onNodeWithText("Ardia").getUnclippedBoundsInRoot().left

    @Test
    fun aShortSwipeSnapsBackAndDoesNothing() {
        compose.setContent { Row() }
        val before = titleLeft()

        drag(0.7f, hold = false)

        assertEquals(0, edits)
        assertEquals(0, deletes)
        assertEquals(before, titleLeft())
    }

    @Test
    fun aRowHeldAt70PercentSnapsBackInBothDirections() {
        compose.setContent { Row() }
        val before = titleLeft()

        drag(0.7f)
        assertEquals(before, titleLeft())
        drag(-0.7f)
        assertEquals(before, titleLeft())

        assertEquals(0, edits)
        assertEquals(0, deletes)
    }

    @Test
    fun aRowHeldAt70PercentSnapsBackInARightToLeftLayout() {
        compose.setContent { Row(direction = LayoutDirection.Rtl) }
        val before = titleLeft()

        drag(0.7f)
        assertEquals(before, titleLeft())
        drag(-0.7f)
        assertEquals(before, titleLeft())

        assertEquals(0, edits)
        assertEquals(0, deletes)
    }

    @Test
    fun aRowAt80PercentActsHeldOrMovingInBothDirections() {
        compose.setContent { Row() }

        drag(0.8f)
        assertEquals(1, edits)
        drag(0.8f, hold = false)
        assertEquals(2, edits)
        assertEquals(0, deletes)

        drag(-0.8f)
        assertEquals(1, deletes)
        drag(-0.8f, hold = false)
        assertEquals(2, deletes)
        assertEquals(2, edits)
    }

    @Test
    fun aRowAt80PercentActsInARightToLeftLayout() {
        compose.setContent { Row(direction = LayoutDirection.Rtl) }

        drag(-0.8f)
        drag(-0.8f, hold = false)
        assertEquals(2, edits)
        assertEquals(0, deletes)

        drag(0.8f)
        drag(0.8f, hold = false)
        assertEquals(2, deletes)
        assertEquals(2, edits)
    }

    @Test
    fun aRowThatIsSlowlyTakenBackDoesNothing() {
        compose.setContent { Row() }

        listOf(1f, -1f).forEach { side ->
            compose.onNodeWithTag("swipe").performTouchInput {
                down(center)
                repeat(300) { moveBy(Offset(side * width * 0.6f / 300, 0f), delayMillis = 10) }
                // Lifted while it still moves back, near half of its width.
                repeat(50) { moveBy(Offset(-side * width * 0.1f / 50, 0f), delayMillis = 10) }
                up()
            }
            compose.waitForIdle()
        }

        assertEquals(0, edits)
        assertEquals(0, deletes)
    }

    /** A quick flick of [fraction] of the width in 100 ms, lifted while it still moves. */
    private fun fling(fraction: Float) {
        compose.onNodeWithTag("swipe").performTouchInput {
            val distance = width * fraction + sign(fraction) * viewConfiguration.touchSlop
            down(center)
            repeat(10) { moveBy(Offset(distance / 10, 0f), delayMillis = 10) }
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun aQuickFlingShortOf75PercentSnapsBackInBothDirections() {
        compose.setContent { Row() }
        val before = titleLeft()

        listOf(0.4f, -0.4f, 0.7f, -0.7f).forEach {
            fling(it)
            assertEquals(before, titleLeft())
        }

        assertEquals(0, edits)
        assertEquals(0, deletes)
    }

    @Test
    fun aQuickFlingPast75PercentActs() {
        compose.setContent { Row() }

        fling(0.8f)
        assertEquals(1, edits)
        assertEquals(0, deletes)
        fling(-0.8f)
        assertEquals(1, deletes)
        assertEquals(1, edits)
    }

    @Test
    fun aRightToLeftFlingHasTheSameLimit() {
        compose.setContent { Row(direction = LayoutDirection.Rtl) }

        fling(0.7f)
        fling(-0.7f)
        assertEquals(0, edits)
        assertEquals(0, deletes)

        fling(-0.8f)
        assertEquals(1, edits)
        assertEquals(0, deletes)
    }

    @Test
    fun aFlingBackFromPast75PercentDoesNothing() {
        compose.setContent { Row() }

        listOf(1f, -1f).forEach { side ->
            compose.onNodeWithTag("swipe").performTouchInput {
                val distance = side * (width * 0.95f + viewConfiguration.touchSlop)
                down(center)
                repeat(100) { moveBy(Offset(distance / 100, 0f), delayMillis = 10) }
                moveBy(Offset.Zero, delayMillis = 300)
                // Back quickly, but lifted while the row is still past the limit.
                repeat(5) { moveBy(Offset(-side * width * 0.02f, 0f), delayMillis = 10) }
                up()
            }
            compose.waitForIdle()
        }

        assertEquals(0, edits)
        assertEquals(0, deletes)
    }

    @Test
    fun aRowRebuiltWhileItIsDraggedDoesNothing() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Row() }

        compose.onNodeWithTag("swipe").performTouchInput {
            down(center)
            repeat(300) { moveBy(Offset(-width * 0.6f / 300, 0f), delayMillis = 10) }
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertEquals(0, deletes)
        assertEquals(0, edits)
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
}

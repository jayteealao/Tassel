package xyz.graphitenerd.tassel

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.ui.state.part

/** A part of a screen state follows it, whichever thread changes the state and whoever reads. */
@RunWith(AndroidJUnit4::class)
class StatePartTest {
    @get:Rule
    val rule = createComposeRule()

    private val whole = mutableStateOf("old")

    /** Changes the state as a transform does: on its own thread, in a snapshot that it applies. */
    private fun changeTo(value: String) =
        thread { Snapshot.withMutableSnapshot { whole.value = value } }.join()

    /**
     * With `derivedStateOf` this kept "old" for good. A read outside a composition works in the
     * snapshot that everybody changes: the new value came after the part was worked out and before the
     * dependencies were noted, so the old part was kept as the part of the new value.
     */
    @Test
    fun a_change_during_a_read_outside_a_composition_shows_at_the_next_read() {
        var duringRead: (() -> Unit)? = { changeTo("new") }
        val part = whole.part { value -> value.also { duringRead?.also { duringRead = null }?.invoke() } }

        part.value

        assertEquals("new", part.value)
    }

    @Test
    fun a_screen_that_reads_the_part_follows_a_change_on_another_thread() {
        val part = whole.part { it.length }
        var shown = 0
        rule.setContent { shown = part.value }
        rule.waitForIdle()

        changeTo("newest")

        rule.waitForIdle()
        assertEquals(6, shown)
    }
}

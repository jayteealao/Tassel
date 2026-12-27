package xyz.graphitenerd.tassel.ui.state

import androidx.compose.runtime.State

/**
 * One part of a screen state, worked out on every read. [select] only picks what is there already.
 *
 * Use this and not `derivedStateOf` on the state of a transform, which changes on a background thread.
 * A derived state notes what it depends on after it has worked out its value. Outside a composition,
 * as in a click handler, a change can come in between the two: the old value then counts as the value
 * of the new state, and stays until the state changes once more.
 */
fun <T, R> State<T>.part(select: (T) -> R): State<R> {
    val whole = this
    return object : State<R> {
        override val value: R get() = select(whole.value)
    }
}

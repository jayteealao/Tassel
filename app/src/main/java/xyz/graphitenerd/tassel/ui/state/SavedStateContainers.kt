package xyz.graphitenerd.tassel.ui.state

import android.os.Bundle
import androidx.compose.runtime.saveable.Saver
import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.SavedStateContainer

/**
 * A [SavedStateContainer] saved in this handle under [key], for the `rememberSaveable` state of a
 * screen-state transform: what was saved before a process death comes back, and the container is
 * saved again with the handle.
 */
fun SavedStateHandle.transformContainer(key: String): SavedStateContainer {
    val container = SavedStateContainer()
    container.restoreState(get<Bundle>(key))
    setSavedStateProvider(key) { container.saveState() }
    return container
}

/**
 * Saves a set of ids as a [LongArray], a type saved state always accepts. A selection is a set, so
 * checking a row and toggling it cost the same at any size; the set keeps the order of selection.
 */
val LongSetSaver: Saver<Set<Long>, LongArray> = Saver(
    save = { it.toLongArray() },
    restore = { it.toCollection(LinkedHashSet()) }
)

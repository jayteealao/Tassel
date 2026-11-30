package xyz.graphitenerd.tassel.ui.state

import android.os.Bundle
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

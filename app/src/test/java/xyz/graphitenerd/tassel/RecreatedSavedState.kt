package xyz.graphitenerd.tassel

import android.os.Bundle
import androidx.lifecycle.SavedStateHandle

/** A handle as the system rebuilds it after a process death, from the bundle this one saved. */
fun SavedStateHandle.recreated(): SavedStateHandle {
    val bundle: Bundle = savedStateProvider().saveState()
    // sdlc-debt: Bundle.get(String) is deprecated; a generic copy has no value class for the typed getter.
    // Ceiling: test-only, breaks if the platform removes Bundle.get. Upgrade: copy through
    // androidx.savedstate's SavedStateReader (read { toMap() }) once savedstate is stable in the build.
    @Suppress("DEPRECATION")
    return SavedStateHandle(bundle.keySet().associateWith { bundle.get(it) })
}

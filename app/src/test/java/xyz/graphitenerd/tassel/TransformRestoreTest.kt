package xyz.graphitenerd.tassel

import android.os.Build
import android.os.Bundle
import androidx.appstate.transform.testing.TransformTestScope
import androidx.appstate.transform.testing.transformTest
import androidx.appstate.transform.transform
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.ui.state.transformContainer

/** The saved-state bridge brings `rememberSaveable` state of a transform back after recreation. */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class TransformRestoreTest {

    @Test
    fun saveable_state_comes_back_on_a_handle_restored_from_its_bundle() = transformTest {
        val handle = SavedStateHandle()
        val events = Channel<String>(Channel.UNLIMITED)
        val first = queryTransform(handle, events)
        settle()
        events.trySend("rust")
        settle()
        assertEquals("rust", first.value)

        val restoredHandle = handle.recreated()
        val second = queryTransform(restoredHandle, Channel())
        settle()
        assertEquals("rust", second.value)
    }

    @Test
    fun a_fresh_handle_gives_the_default() = transformTest {
        val state = queryTransform(SavedStateHandle(), Channel())
        settle()
        assertEquals("", state.value)
    }

    // One block for every transform of a test, as one ViewModel class builds it: saved state is
    // keyed by the position of the state in the block.
    private fun TransformTestScope.queryTransform(
        handle: SavedStateHandle,
        events: Channel<String>
    ): State<String> =
        transform("unset", backgroundScope, handle.transformContainer("screen"), testDispatcher) {
            var query by rememberSaveable { mutableStateOf("") }
            LaunchedEffect(Unit) { for (e in events) query = e }
            query
        }

    private fun TransformTestScope.settle() {
        repeat(3) {
            Snapshot.sendApplyNotifications()
            advance()
        }
    }
}

/** A handle as the system rebuilds it after a process death, from the bundle this one saved. */
fun SavedStateHandle.recreated(): SavedStateHandle {
    val bundle: Bundle = savedStateProvider().saveState()
    // sdlc-debt: Bundle.get(String) is deprecated; a generic copy has no value class for the typed getter.
    // Ceiling: test-only, breaks if the platform removes Bundle.get. Upgrade: copy through
    // androidx.savedstate's SavedStateReader (read { toMap() }) once savedstate is stable in the build.
    @Suppress("DEPRECATION")
    return SavedStateHandle(bundle.keySet().associateWith { bundle.get(it) })
}

package xyz.graphitenerd.tassel.data.appstate

import android.util.Log
import androidx.appstate.datastore.syncToDataStore
import androidx.appstate.statestore.StateStore
import androidx.appstate.statestore.StateStoreKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the app-wide [StateStore] in step with the app state file at [path]: each persisted key
 * gets its stored value back once, and every later change is written to the file.
 *
 * The sync only looks after keys already in the store, so [start] puts every key of [keys] in it
 * first.
 */
class AppStateSync(
    private val stateStore: StateStore,
    private val path: String,
    private val scope: CoroutineScope,
    private val keys: List<StateStoreKey<*>> = PERSISTED_APP_STATE_KEYS,
) {
    private val started = AtomicBoolean(false)

    /** Starts the sync; later calls do nothing. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        keys.forEach { stateStore.getState(it) }
        scope.launch {
            try {
                stateStore.syncToDataStore(path, scope)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A damaged file must not stop the app: the settings keep their defaults.
                Log.e("AppStateSync", "The app state file could not be read or written", e)
            }
        }
    }
}

package xyz.graphitenerd.tassel.data.appstate

import android.util.Log
import androidx.appstate.datastore.PersistToDataStore
import androidx.appstate.datastore.syncToDataStore
import androidx.appstate.statestore.StateStore
import androidx.appstate.statestore.StateStoreKey
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Keeps the app-wide [StateStore] in step with the app state file at [path]: each persisted key
 * gets its stored value back once, and every later change is written to the file.
 *
 * The sync only looks after keys already in the store, so [start] puts every key of [keys] in it
 * first. The library restores the stored values asynchronously, so [start] also reads the file once,
 * on the calling thread, and puts each stored value in the store: the first frame then already has
 * the person's choices (the theme above all), not the defaults.
 */
class AppStateSync(
    private val stateStore: StateStore,
    private val path: String,
    private val scope: CoroutineScope,
    private val keys: List<StateStoreKey<*>> = PERSISTED_APP_STATE_KEYS
) {
    private val started = AtomicBoolean(false)

    /** Starts the sync; later calls do nothing. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        keys.forEach { stateStore.getState(it) }
        seedFromFile()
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

    /**
     * Puts each value stored in the file into the store. The file is the library's own format: a
     * JSON object of key name to the JSON of the value. A missing file leaves the defaults, and a
     * damaged one is logged and leaves them too.
     */
    private fun seedFromFile() {
        val file = File(path)
        if (!file.exists()) return
        try {
            val stored = Json.decodeFromString<Map<String, String>>(file.readText())
            keys.forEach { key ->
                val persisted = key as? PersistToDataStore<*> ?: return@forEach
                stored[persisted.name]?.let { seed(key, it) }
            }
        } catch (e: Exception) {
            Log.e("AppStateSync", "The app state file could not be read at start", e)
        }
    }

    // sdlc-debt: one unchecked cast; a persisted key is both a StateStoreKey<T> and a
    // PersistToDataStore<T> of the same T, which the key list cannot say. Upgrade path: a typed
    // list of persisted keys if the library exposes one.
    @Suppress("UNCHECKED_CAST")
    private fun seed(key: StateStoreKey<*>, json: String) {
        val typedKey = key as StateStoreKey<Any?>
        val persisted = key as PersistToDataStore<Any?>
        stateStore.setState(typedKey, Json.decodeFromString(persisted.serializer, json))
    }
}

package xyz.graphitenerd.tassel.data.appstate

import android.util.Log
import androidx.appstate.datastore.PersistToDataStore
import androidx.appstate.datastore.StateStorePreferences
import androidx.appstate.datastore.StateStoreSerializer
import androidx.appstate.datastore.syncToDataStore
import androidx.appstate.statestore.StateStore
import androidx.appstate.statestore.StateStoreKey
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

/**
 * Keeps the app-wide [StateStore] in step with the app state file at [path]: each persisted key
 * gets its stored value back once, at the start, and every later change is written to the file.
 *
 * The sync only looks after keys already in the store, so [start] puts every key of [keys] in it
 * first. [start] reads the file once, on the calling thread, and puts each stored value in the store:
 * the first frame then already has the person's choices (the theme above all), not the defaults. The
 * library would read the file again a moment later and put the stored values back over a choice made
 * in between, so it only writes ([WritesOnly]).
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
        val seeded = seedFromFile()
        scope.launch {
            try {
                val file = DataStoreFactory.create(
                    storage = OkioStorage(FileSystem.SYSTEM, StateStoreSerializer) { path.toPath() },
                    scope = scope
                )
                // After a failed read the store holds defaults, which must not replace the file: the
                // library then reads it itself, and stops when it cannot.
                stateStore.syncToDataStore(if (seeded) WritesOnly(file, scope) else file)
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
     * damaged one is logged and leaves them too. Returns whether the store now holds what the file
     * does.
     */
    private fun seedFromFile(): Boolean {
        val file = File(path)
        if (!file.exists()) return true
        return try {
            val stored = Json.decodeFromString<Map<String, String>>(file.readText())
            keys.forEach { key ->
                val persisted = key as? PersistToDataStore<*> ?: return@forEach
                stored[persisted.name]?.let { seed(key, it) }
            }
            true
        } catch (e: Exception) {
            Log.e("AppStateSync", "The app state file could not be read at start", e)
            false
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

/**
 * The app state file as a place to write to: it looks empty when read, so the library finds nothing
 * to put back in the store and writes what the store holds. A write that changes nothing, as each
 * start makes for each key, leaves the file alone.
 *
 * A write that has begun is finished, also when its caller is cancelled. The library notes a value as
 * written before it is, and at a start it can cancel that write to begin it again: it would then find
 * the note, and the value would never get to the file. So the write runs in [scope], that of the file,
 * and ends with it. One that was cancelled before it began is not made: a newer value can follow it.
 */
internal class WritesOnly(
    private val file: DataStore<StateStorePreferences>,
    private val scope: CoroutineScope
) : DataStore<StateStorePreferences> {

    override val data: Flow<StateStorePreferences> = flowOf(StateStoreSerializer.defaultValue)

    override suspend fun updateData(
        transform: suspend (StateStorePreferences) -> StateStorePreferences
    ): StateStorePreferences {
        val caller = currentCoroutineContext().job
        return scope.async {
            file.updateData { stored ->
                caller.ensureActive()
                val changed = transform(stored)
                // DataStore writes unless both are equal, and the library's type has no equals of its
                // own.
                if (textOf(changed) == textOf(stored)) stored else changed
            }
        }.await()
    }

    private suspend fun textOf(preferences: StateStorePreferences): String =
        Buffer().also { StateStoreSerializer.writeTo(preferences, it) }.readUtf8()
}

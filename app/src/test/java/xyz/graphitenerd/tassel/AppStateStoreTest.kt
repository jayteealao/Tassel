package xyz.graphitenerd.tassel

import android.os.Build
import androidx.appstate.statestore.StateStore
import androidx.appstate.statestore.StateStoreKey
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.appstate.AppStateSync
import xyz.graphitenerd.tassel.data.appstate.LastFolderKey
import xyz.graphitenerd.tassel.data.appstate.PERSISTED_APP_STATE_KEYS
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.data.appstate.ThemeChoiceKey
import xyz.graphitenerd.tassel.data.appstate.WideNavForm
import xyz.graphitenerd.tassel.data.appstate.WideNavFormKey
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/** Settings written to the app state file come back in a new process; others start fresh. */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class AppStateStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /**
     * Runs the sync, and with it DataStore's writes, one step at a time. A test that reads the file
     * while the sync runs reads it here too, so a read never overlaps a write: Windows refuses to
     * replace a file that is open, and the sync stops for good at a write that fails.
     */
    private val disk = Dispatchers.Default.limitedParallelism(1)

    private suspend fun textOf(path: String): String = withContext(disk) {
        File(path).takeIf { it.exists() }?.readText().orEmpty()
    }

    /** A key the app does not keep across process death. */
    private object ScratchKey : StateStoreKey<Int>(0)

    @Test
    fun stored_settings_come_back_and_unkept_state_does_not() = runBlocking {
        val path = File(tmp.root, "app_state.json").path

        val first = CoroutineScope(SupervisorJob() + disk)
        val storeA = StateStore()
        AppStateSync(storeA, path, first, PERSISTED_APP_STATE_KEYS + ScratchKey).start()
        storeA.setState(ThemeChoiceKey, ThemeChoice.DARK)
        storeA.setState(LastFolderKey, 7L)
        storeA.setState(WideNavFormKey, WideNavForm.RAIL)
        storeA.setState(ScratchKey, 5)
        awaitUntil {
            val text = textOf(path)
            "theme_choice" in text && "DARK" in text && "last_folder_id" in text && "7" in text &&
                "wide_nav_form" in text && "RAIL" in text
        }
        // One store per file: the first process ends before the next one opens it.
        first.coroutineContext.job.cancelAndJoin()

        val second = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val storeB = StateStore()
        AppStateSync(storeB, path, second, PERSISTED_APP_STATE_KEYS + ScratchKey).start()
        awaitUntil {
            storeB.getState(ThemeChoiceKey).value == ThemeChoice.DARK &&
                storeB.getState(LastFolderKey).value == 7L &&
                storeB.getState(WideNavFormKey).value == WideNavForm.RAIL
        }
        assertEquals(0, storeB.getState(ScratchKey).value)
        second.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun the_file_the_library_writes_is_read_back_at_once_before_any_library_restore() = runBlocking {
        val path = File(tmp.root, "seed.json").path
        val first = CoroutineScope(SupervisorJob() + disk)
        val storeA = StateStore()
        AppStateSync(storeA, path, first).start()
        storeA.setState(ThemeChoiceKey, ThemeChoice.DARK)
        storeA.setState(LastFolderKey, 9L)
        awaitUntil {
            val text = textOf(path)
            "DARK" in text && "9" in text
        }
        first.coroutineContext.job.cancelAndJoin()

        // A scope that is already cancelled never runs the library's own restore, so only the
        // synchronous read of start() can put the stored values in the store.
        val dead = CoroutineScope(Job().apply { cancel() })
        val storeB = StateStore()
        AppStateSync(storeB, path, dead).start()

        assertEquals(ThemeChoice.DARK, storeB.getState(ThemeChoiceKey).value)
        assertEquals(9L, storeB.getState(LastFolderKey).value)
    }

    @Test
    fun an_empty_file_gives_every_default() = runBlocking {
        val path = File(tmp.root, "fresh.json").path
        val scope = CoroutineScope(SupervisorJob() + disk)
        val store = StateStore()
        AppStateSync(store, path, scope).start()
        // The sync writes the values it holds once it has read the file.
        awaitUntil { "theme_choice" in textOf(path) }

        assertEquals(ThemeChoice.SYSTEM, store.getState(ThemeChoiceKey).value)
        assertEquals(HOME_FOLDER_ID, store.getState(LastFolderKey).value)
        assertEquals(WideNavForm.BOTTOM_BAR, store.getState(WideNavFormKey).value)
        scope.coroutineContext.job.cancelAndJoin()
    }

    private suspend fun awaitUntil(condition: suspend () -> Boolean) {
        withTimeout(10_000) {
            while (true) {
                Snapshot.sendApplyNotifications()
                if (condition()) break
                delay(20)
            }
        }
    }
}

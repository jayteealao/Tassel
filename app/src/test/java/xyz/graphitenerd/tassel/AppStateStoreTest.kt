package xyz.graphitenerd.tassel

import androidx.appstate.datastore.StateStoreSerializer
import androidx.appstate.statestore.StateStore
import androidx.appstate.statestore.StateStoreKey
import androidx.compose.runtime.snapshots.Snapshot
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.Buffer
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.appstate.AppStateSync
import xyz.graphitenerd.tassel.data.appstate.PERSISTED_APP_STATE_KEYS
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.data.appstate.ThemeChoiceKey
import xyz.graphitenerd.tassel.data.appstate.WideNavForm
import xyz.graphitenerd.tassel.data.appstate.WideNavFormKey
import xyz.graphitenerd.tassel.data.appstate.WritesOnly

/** Settings written to the app state file come back in a new process; others start fresh. */
@RunWith(AndroidJUnit4::class)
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
        storeA.setState(WideNavFormKey, WideNavForm.RAIL)
        storeA.setState(ScratchKey, 5)
        awaitUntil {
            val text = textOf(path)
            "theme_choice" in text && "DARK" in text &&
                "wide_nav_form" in text && "RAIL" in text
        }
        // One store per file: the first process ends before the next one opens it.
        first.coroutineContext.job.cancelAndJoin()

        val second = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val storeB = StateStore()
        AppStateSync(storeB, path, second, PERSISTED_APP_STATE_KEYS + ScratchKey).start()
        awaitUntil {
            storeB.getState(ThemeChoiceKey).value == ThemeChoice.DARK &&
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
        storeA.setState(WideNavFormKey, WideNavForm.RAIL)
        awaitUntil {
            val text = textOf(path)
            "DARK" in text && "RAIL" in text
        }
        first.coroutineContext.job.cancelAndJoin()

        // A scope that is already cancelled never runs the library's own restore, so only the
        // synchronous read of start() can put the stored values in the store.
        val dead = CoroutineScope(Job().apply { cancel() })
        val storeB = StateStore()
        AppStateSync(storeB, path, dead).start()

        assertEquals(ThemeChoice.DARK, storeB.getState(ThemeChoiceKey).value)
        assertEquals(WideNavForm.RAIL, storeB.getState(WideNavFormKey).value)
    }

    @Test
    fun a_setting_changed_before_the_file_is_read_again_stays_changed() = runBlocking {
        val path = File(tmp.root, "early.json").path
        File(path).writeText(
            """{"theme_choice":"\"LIGHT\"","wide_nav_form":"\"RAIL\"","of_a_later_version":"1"}"""
        )
        val first = CoroutineScope(SupervisorJob() + disk)
        // Nothing of the library runs until the person has chosen.
        val chosen = CountDownLatch(1)
        first.launch { chosen.await() }
        val storeA = StateStore()
        AppStateSync(storeA, path, first).start()
        assertEquals(ThemeChoice.LIGHT, storeA.getState(ThemeChoiceKey).value)

        storeA.setState(ThemeChoiceKey, ThemeChoice.DARK)
        chosen.countDown()

        awaitUntil { "DARK" in textOf(path) }
        assertEquals(ThemeChoice.DARK, storeA.getState(ThemeChoiceKey).value)
        // The rest of the file stays as it was.
        assertTrue("RAIL" in textOf(path) && "of_a_later_version" in textOf(path))
        first.coroutineContext.job.cancelAndJoin()

        val second = CoroutineScope(SupervisorJob() + disk)
        val storeB = StateStore()
        AppStateSync(storeB, path, second).start()
        assertEquals(ThemeChoice.DARK, storeB.getState(ThemeChoiceKey).value)
        assertEquals(WideNavForm.RAIL, storeB.getState(WideNavFormKey).value)
        second.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun a_damaged_file_stops_neither_the_app_nor_a_choice() = runBlocking {
        val path = File(tmp.root, "damaged.json").path
        File(path).writeText("{not json")
        val failures = CopyOnWriteArrayList<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob() + disk + CoroutineExceptionHandler { _, e -> failures += e }
        )
        // The sync does not run, and so cannot end, before the test has hold of it.
        val held = CountDownLatch(1)
        scope.launch { held.await() }
        val store = StateStore()
        AppStateSync(store, path, scope).start()
        val sync = scope.coroutineContext.job.children.last()
        held.countDown()
        store.setState(ThemeChoiceKey, ThemeChoice.DARK)

        // The sync gives up by itself, with nothing thrown into the scope of the app.
        awaitUntil { sync.isCompleted }
        assertEquals(emptyList<Throwable>(), failures)
        assertEquals(ThemeChoice.DARK, store.getState(ThemeChoiceKey).value)
        scope.coroutineContext.job.cancelAndJoin()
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
        assertEquals(WideNavForm.BOTTOM_BAR, store.getState(WideNavFormKey).value)
        scope.coroutineContext.job.cancelAndJoin()
    }

    /**
     * The library does this at a start: it cancels a write that has begun, and takes the value for
     * written. The setting then never got to the file, so it was gone in the next process.
     */
    @Test
    fun a_write_that_is_cancelled_after_it_began_still_gets_to_the_file() = runBlocking {
        val path = File(tmp.root, "cancelled.json").path
        val scope = CoroutineScope(SupervisorJob() + disk)
        val file = DataStoreFactory.create(
            storage = OkioStorage(FileSystem.SYSTEM, StateStoreSerializer) { path.toPath() },
            scope = scope
        )
        val dark = StateStoreSerializer.readFrom(Buffer().writeUtf8("""{"theme_choice":"\"DARK\""}"""))

        val write = scope.launch(start = CoroutineStart.LAZY) {
            val itself = coroutineContext.job
            WritesOnly(file, scope).updateData {
                itself.cancel()
                dark
            }
        }
        write.join()

        assertTrue("DARK" in textOf(path))
        scope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun a_write_that_waits_ends_with_the_scope_of_the_file() = runBlocking {
        val path = File(tmp.root, "ended.json").path
        val scope = CoroutineScope(SupervisorJob() + disk)
        // The file cannot be written before the scope is cancelled.
        val held = CountDownLatch(1)
        scope.launch { held.await() }
        val file = DataStoreFactory.create(
            storage = OkioStorage(FileSystem.SYSTEM, StateStoreSerializer) { path.toPath() },
            scope = scope
        )
        val write = scope.launch(Dispatchers.Unconfined) { WritesOnly(file, scope).updateData { it } }
        assertTrue(write.isActive)

        scope.coroutineContext.job.cancel()
        held.countDown()

        withTimeout(10_000) { scope.coroutineContext.job.join() }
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

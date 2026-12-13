package xyz.graphitenerd.tassel

import android.os.Handler
import android.os.Looper
import androidx.appstate.transform.transform
import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import org.robolectric.pluginapi.TestEnvironmentLifecyclePlugin

/**
 * Sends the snapshot apply notifications of the transform library on the main thread in every
 * Robolectric test, so no background thread sends them.
 *
 * The appstate transform library has a process-wide notifier, started by the first transform that
 * runs and kept on that transform's dispatcher. A moment after each write to global snapshot state
 * it calls `Snapshot.sendApplyNotifications()` there. MainApplication's state sync runs a transform
 * on Dispatchers.IO in every test, so that call came from a background thread at a time set by the
 * scheduler. It could take the test thread's pending writes and tell the observers about them on
 * its own thread while the test went on: the test's own `sendApplyNotifications()`, or the Compose
 * rule's idle check, found nothing pending and returned before the recomposer had heard of the
 * change. Which write was missed depended on how busy the machine was, and each loaded CI run
 * failed a different test.
 *
 * Before each test's application starts, this plugin runs one transform on [MainLooperDispatcher]
 * and stops it. The notifier keeps that dispatcher for the rest of the process, so it now runs on
 * the main looper, as Compose's own snapshot manager does on a device: whenever a test runs the
 * looper (the Compose rule's idle wait, `shadowOf(mainLooper).idle()`, Espresso), and never at the
 * same time as the test. A test that writes state and then only moves the Compose clock must still
 * wait for idle or send the notifications itself, as it would have to with Compose alone. The app's
 * code is unchanged.
 *
 * Registered in `META-INF/services/org.robolectric.pluginapi.TestEnvironmentLifecyclePlugin`.
 * Robolectric loads it inside each sandbox, so each sandbox's notifier is set before its first
 * transform.
 */
class SnapshotNotificationsOnTestThread : TestEnvironmentLifecyclePlugin {
    override fun onSetupApplicationState() {
        notifyOnTheMainLooper
    }

    private companion object {
        /** Runs once per sandbox, before any other transform of that sandbox. */
        val notifyOnTheMainLooper: Unit by lazy {
            // The transform starts at once (it is launched undispatched) and hands its dispatcher
            // to the notifier before it first suspends. The notifier runs in a scope of its own,
            // so it outlives this transform, which is stopped straight away.
            val scope = CoroutineScope(MainLooperDispatcher)
            transform(Unit, scope, dispatcher = MainLooperDispatcher) { it }
            scope.cancel()
            // Each write posts the held work again if its message is gone; see MainLooperDispatcher.
            Snapshot.registerGlobalWriteObserver { MainLooperDispatcher.post() }
            Unit
        }
    }

    /**
     * Runs its work on the main looper. It holds the work itself, not only the looper's message:
     * Robolectric empties the main looper when a test ends and when the next one starts, and work
     * lost with its message would leave the notifier waiting for good, silent for the rest of the
     * run. [post] puts the message back whenever work is held and no message is queued for it.
     */
    private object MainLooperDispatcher : CoroutineDispatcher() {
        private val work = ConcurrentLinkedQueue<Runnable>()
        private var handler: Handler? = null
        private val drain = Runnable { while (true) (work.poll() ?: break).run() }

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            work.add(block)
            post()
        }

        /** Cheap enough to call on every write; it can run under the snapshot lock. */
        fun post() {
            if (work.isEmpty()) return
            // The first test of a sandbox sets this plugin up before the main looper exists.
            val looper = Looper.getMainLooper() ?: return
            synchronized(this) {
                val main = handler?.takeIf { it.looper === looper }
                    ?: Handler(looper).also { handler = it }
                if (!main.hasCallbacks(drain)) main.post(drain)
            }
        }
    }
}

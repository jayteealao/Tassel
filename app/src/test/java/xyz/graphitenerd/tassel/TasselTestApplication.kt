package xyz.graphitenerd.tassel

import android.app.Application

/**
 * The application of every Robolectric test, named in `robolectric.properties`.
 *
 * MainApplication starts the app-wide state sync when it is created: a transform that composes on
 * Dispatchers.IO for as long as the process lives, and one more for every test, since Robolectric
 * creates the application again for each. When that composition applies its snapshot, Compose
 * applies every pending write to global state with it and tells the observers on the IO thread.
 * A test that had just written state and then called `Snapshot.sendApplyNotifications()` found
 * nothing left to send and ran its dispatcher before the observers had queued their work, so the
 * transform under test missed the change on a busy machine.
 *
 * No test uses MainApplication's injected graph: tests build their view models, stores and syncs
 * themselves. This application starts nothing, so the only compositions in a test are the test's
 * own.
 */
class TasselTestApplication : Application()

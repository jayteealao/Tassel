package xyz.graphitenerd.tassel

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable

/**
 * [Dispatchers.IO], with a count of what is queued or runs on it, so that a test waits for the end
 * of the work and not for a time. Work that is no coroutine counts itself with [begin] and [end].
 *
 * Each piece of work queues what follows it before it ends. So when nothing is under way and nothing
 * has begun since, nothing more comes until the test or the main looper does something.
 */
class BackgroundWork : CoroutineDispatcher() {
    private val lock = Object()
    private var underWay = 0
    private var begun = 0L
    private var lastEnd = 0L

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        begin()
        Dispatchers.IO.dispatch(context) {
            try {
                block.run()
            } finally {
                end()
            }
        }
    }

    fun begin() = synchronized(lock) {
        underWay++
        begun++
        Unit
    }

    fun end() = synchronized(lock) {
        lastEnd = System.currentTimeMillis()
        if (--underWay == 0) lock.notifyAll()
    }

    /** Whether nothing is under way, and running [others] started nothing. */
    fun isDoneAfter(others: () -> Unit): Boolean {
        val before = synchronized(lock) { begun.takeIf { underWay == 0 } }
        others()
        return before != null && synchronized(lock) { underWay == 0 && begun == before }
    }

    /** Waits until nothing is under way, but [millis] at most. */
    fun awaitEnd(millis: Long) = synchronized(lock) {
        if (underWay > 0) lock.wait(millis)
    }

    /** What a test does next gets a later time than all that is done, as it does for a person. */
    fun awaitLaterTime() = awaitTimeAfter(synchronized(lock) { lastEnd })
}

/** Waits until the clock shows a later millisecond, so that a later change has a later time. */
fun awaitLaterTime() = awaitTimeAfter(System.currentTimeMillis())

private fun awaitTimeAfter(millis: Long) {
    while (System.currentTimeMillis() <= millis) Thread.onSpinWait()
}

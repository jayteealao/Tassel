package xyz.graphitenerd.tassel.ui

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Deletion

/**
 * One message about a delete: [deletion] is gone and can be undone, or its Undo failed
 * ([undoFailed]) and can be tried again; without a [deletion], the delete itself failed.
 */
class DeleteNotice(val deletion: Deletion?, val undoFailed: Boolean = false)

/**
 * The deletes of one screen and their Undo. One message shows at a time. When it closes, when the
 * next one takes its place or when the screen is gone for good, the Undo has passed and the delete
 * stands. Each ViewModel that deletes owns one, and closes with it.
 */
class DeleteController(
    private val bookmarks: IBookmarkRepository,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher
) : AutoCloseable {
    private val _notice = MutableStateFlow<DeleteNotice?>(null)

    /** The message to show now, or null. */
    val notice: StateFlow<DeleteNotice?> = _notice.asStateFlow()

    @Volatile
    private var closed = false

    init {
        // The deletes stand already, so the message only leaves the screen.
        scope.launch { bookmarks.undosPassed.collect { _notice.value = null } }
    }

    /** Deletes the bookmarks [bookmarkIds] and the folders [folderIds], all or nothing. */
    fun delete(bookmarkIds: List<Long>, folderIds: List<Long> = emptyList()) {
        scope.launch(dispatcher) {
            try {
                val deletion = bookmarks.delete(bookmarkIds, folderIds)
                if (deletion.size > 0) show(DeleteNotice(deletion))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The kind alone: the message can hold a link.
                Log.w("Tassel", "A delete failed: ${e.javaClass.simpleName}")
                show(DeleteNotice(null))
            }
        }
    }

    /** Brings back all that [deletion] took; when that fails, nothing, and the message says so. */
    fun undo(deletion: Deletion) {
        // Taken off the screen first, so that its closing does not let the delete stand.
        _notice.getAndUpdate { if (it?.deletion === deletion) null else it }
        bookmarks.undoDelete(deletion) { show(DeleteNotice(deletion, undoFailed = true)) }
    }

    /** The message [shown] closed, by Undo or by time: it does not come back. */
    fun done(shown: DeleteNotice) {
        if (_notice.compareAndSet(shown, null)) shown.deletion?.let(bookmarks::deleteStands)
    }

    private fun show(next: DeleteNotice) {
        val before = _notice.getAndUpdate { next }?.deletion
        if (before != null && before !== next.deletion) bookmarks.deleteStands(before)
        if (closed) done(next)
    }

    override fun close() {
        closed = true
        _notice.value?.let(::done)
    }
}

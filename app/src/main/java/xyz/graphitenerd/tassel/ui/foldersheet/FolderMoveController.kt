package xyz.graphitenerd.tassel.ui.foldersheet

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.data.repository.FolderMoves
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.data.repository.MovedItems
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/**
 * One move that can be undone: what it did to each bookmark, and where each moved folder
 * ([folderParents]) was before it went to the folder [targetLabel]. [id] tells two moves apart.
 */
data class MoveRecord(
    val id: Long,
    val bookmarks: List<BookmarkChange>,
    val folderParents: Map<Long, Long>,
    val targetLabel: String
) {
    val bookmarkCount: Int get() = bookmarks.size
    val folderCount: Int get() = folderParents.size
}

/** An undo that sent [count] bookmarks to Home because their folder no longer exists. */
data class UndoFallback(val id: Long, val count: Int)

/**
 * Moves bookmarks and folders into the folder that [sheet] confirms, and undoes the last move:
 * the sheet, the snackbar state and the undo record. The rules of a move live in [FolderMoves].
 * Each screen that moves items owns one, beside its own sheet.
 */
class FolderMoveController(
    private val bookmarks: IBookmarkRepository,
    private val folders: IFolderRepository,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher
) {
    /** The folder sheet that picks the target; the screen draws it. */
    val sheet = FolderSheetController(folders, scope, dispatcher)

    private val moves = FolderMoves(bookmarks, folders)
    private var moveJob: Job? = null
    private var nextId = 1L

    private val _lastMove = MutableStateFlow<MoveRecord?>(null)

    /** The last move, until it is undone or its snackbar closes; null when nothing moved. */
    val lastMove: StateFlow<MoveRecord?> = _lastMove.asStateFlow()

    private val _undoFallback = MutableStateFlow<UndoFallback?>(null)

    /** The last undo that had to send bookmarks to Home instead of their own folder. */
    val undoFallback: StateFlow<UndoFallback?> = _undoFallback.asStateFlow()

    init {
        scope.launch { bookmarks.emptied.drop(1).collect { forgetAll() } }
    }

    /** Opens the sheet to move [bookmarkIds] (and [folderIds]) away from [fromLabel]. */
    fun open(bookmarkIds: List<Long>, fromLabel: String, folderIds: Set<Long> = emptySet()) {
        sheet.open(
            FolderSheetMode.Move(
                count = bookmarkIds.size + folderIds.size,
                fromLabel = fromLabel,
                excludedFolderIds = folderIds
            ),
            HOME_FOLDER_ID
        )
    }

    /**
     * Moves [bookmarkIds] and [folderIds] into the folder the sheet confirms. Items already there
     * stay as they are; with nothing to move the sheet just closes and no move is recorded. A
     * failure keeps the sheet open with an error and moves no bookmark. [onDone] runs after a
     * successful move. A move that changed something becomes [lastMove].
     */
    fun confirm(bookmarkIds: List<Long>, folderIds: List<Long>, onDone: () -> Unit) {
        val target = sheet.confirmTarget() ?: return
        if (moveJob?.isActive == true) return
        sheet.clearError()
        val session = bookmarks.emptied.value
        moveJob = scope.launch {
            try {
                val record = withContext(dispatcher) {
                    moves.move(bookmarkIds, folderIds, target.id)
                }?.takeUnless { it.isEmpty }?.let { moved ->
                    MoveRecord(
                        id = nextId++,
                        bookmarks = moved.bookmarks,
                        folderParents = moved.folderParents,
                        targetLabel = target.label
                    )
                }
                sheet.dismiss()
                if (record != null) _lastMove.value = record
                // Emptied while it moved: the message is of the session before.
                if (bookmarks.emptied.value != session) forgetAll()
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FolderMoveController", "move failed", e)
                sheet.showError(SheetError.MoveFailed)
            }
        }
    }

    /**
     * Puts each item of [record] back where it was. A bookmark or folder whose earlier folder no
     * longer exists goes to Home, and [undoFallback] counts the bookmarks that did. A failure
     * leaves the items in the target, which is still a valid place. Only the last move can be undone:
     * one from before the phone was emptied could move a folder of the next account.
     */
    fun undo(record: MoveRecord) {
        if (_lastMove.value?.id != record.id) return
        _lastMove.value = null
        val session = bookmarks.emptied.value
        scope.launch {
            try {
                val sentHome = withContext(dispatcher) {
                    moves.undo(MovedItems(record.bookmarks, record.folderParents))
                }
                if (sentHome > 0) _undoFallback.value = UndoFallback(nextId++, sentHome)
                if (bookmarks.emptied.value != session) forgetAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FolderMoveController", "undo failed", e)
            }
        }
    }

    /** Forgets the last move once its snackbar has closed without an undo. */
    fun clearLastMove() {
        _lastMove.value = null
    }

    /** The phone was emptied: no message of before is left to show. */
    private fun forgetAll() {
        _lastMove.value = null
        _undoFallback.value = null
    }
}

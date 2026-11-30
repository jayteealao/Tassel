package xyz.graphitenerd.tassel.ui.foldersheet

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/**
 * One move that can be undone: where each moved bookmark ([bookmarkFolders]) and each moved folder
 * ([folderParents]) was before it went to [targetId]. [id] tells two moves apart.
 */
data class MoveRecord(
    val id: Long,
    val bookmarkFolders: Map<Long, Long>,
    val folderParents: Map<Long, Long>,
    val targetId: Long,
    val targetLabel: String
) {
    val bookmarkCount: Int get() = bookmarkFolders.size
    val folderCount: Int get() = folderParents.size
}

/** An undo that sent [count] bookmarks to Home because their folder no longer exists. */
data class UndoFallback(val id: Long, val count: Int)

/**
 * Moves bookmarks and folders into the folder that [sheet] confirms, and undoes the last move.
 * Each screen that moves items owns one, beside its own sheet.
 */
class FolderMoveController(
    private val bookmarks: IBookmarkRepository,
    private val folders: IFolderRepository,
    private val sheet: FolderSheetController,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher
) {
    private var moveJob: Job? = null
    private var nextId = 1L

    private val _lastMove = MutableStateFlow<MoveRecord?>(null)

    /** The last move, until it is undone or its snackbar closes; null when nothing moved. */
    val lastMove: StateFlow<MoveRecord?> = _lastMove.asStateFlow()

    private val _undoFallback = MutableStateFlow<UndoFallback?>(null)

    /** The last undo that had to send bookmarks to Home instead of their own folder. */
    val undoFallback: StateFlow<UndoFallback?> = _undoFallback.asStateFlow()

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
        moveJob = scope.launch {
            try {
                val record = withContext(dispatcher) {
                    if (isInsideMovedFolders(target.id, folderIds)) return@withContext null
                    val toMove = bookmarks.getBookmarksById(bookmarkIds)
                        .filter { it.folderId != target.id }
                    val foldersToMove = folderIds
                        .filter { it != HOME_FOLDER_ID && it != target.id }
                        .map { folders.getFolderById(it) }
                        .filter { it.parentId != target.id }
                    // Where each item was, read before the write changes it.
                    val bookmarkFolders = toMove.associate {
                        it.id to (it.folderId ?: HOME_FOLDER_ID)
                    }
                    val folderParents = foldersToMove.associate {
                        it.id to (it.parentId ?: HOME_FOLDER_ID)
                    }
                    if (toMove.isNotEmpty()) {
                        bookmarks.moveBookmarks(toMove.map { it.id }, target.id)
                    }
                    if (foldersToMove.isNotEmpty()) {
                        folders.updateFolders(foldersToMove.map { it.copy(parentId = target.id) })
                    }
                    if (bookmarkFolders.isEmpty() && folderParents.isEmpty()) {
                        null
                    } else {
                        MoveRecord(
                            id = nextId++,
                            bookmarkFolders = bookmarkFolders,
                            folderParents = folderParents,
                            targetId = target.id,
                            targetLabel = target.label
                        )
                    }
                }
                sheet.dismiss()
                if (record != null) _lastMove.value = record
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
     * leaves the items in the target, which is still a valid place.
     */
    fun undo(record: MoveRecord) {
        if (_lastMove.value?.id == record.id) _lastMove.value = null
        scope.launch {
            try {
                val sentHome = withContext(dispatcher) {
                    val existing = folders.getFolders().mapTo(HashSet()) { it.id }
                    existing += HOME_FOLDER_ID
                    var fellBack = 0
                    record.bookmarkFolders.entries
                        .groupBy({ it.value }, { it.key })
                        .forEach { (previous, ids) ->
                            val to = if (previous in existing) {
                                previous
                            } else {
                                fellBack += ids.size
                                HOME_FOLDER_ID
                            }
                            bookmarks.moveBookmarks(ids, to)
                        }
                    if (record.folderParents.isNotEmpty()) {
                        val moved = record.folderParents.keys.filter { it in existing }
                            .map { folders.getFolderById(it) }
                        folders.updateFolders(
                            moved.map { folder ->
                                val previous = record.folderParents.getValue(folder.id)
                                folder.copy(
                                    parentId = if (previous in existing) previous else HOME_FOLDER_ID
                                )
                            }
                        )
                    }
                    fellBack
                }
                if (sentHome > 0) _undoFallback.value = UndoFallback(nextId++, sentHome)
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

    /** True when [targetId] is one of [folderIds] or inside one of them, where a folder cannot move. */
    private suspend fun isInsideMovedFolders(targetId: Long, folderIds: List<Long>): Boolean {
        if (folderIds.isEmpty()) return false
        var id: Long? = targetId
        var depth = 0
        while (id != null && depth++ < 64) {
            if (id in folderIds) return true
            id = folders.getFolderById(id).parentId
        }
        return false
    }
}

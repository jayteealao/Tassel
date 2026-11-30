package xyz.graphitenerd.tassel.ui.foldersheet

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository

/**
 * Moves bookmarks and folders into the folder that [sheet] confirms. Each screen that moves items
 * owns one, beside its own sheet.
 */
class FolderMoveController(
    private val bookmarks: IBookmarkRepository,
    private val folders: IFolderRepository,
    private val sheet: FolderSheetController,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
) {
    private var moveJob: Job? = null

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
     * stay as they are; with nothing to move the sheet just closes. A failure keeps the sheet open
     * with an error and moves no bookmark. [onDone] runs after a successful move.
     */
    fun confirm(bookmarkIds: List<Long>, folderIds: List<Long>, onDone: () -> Unit) {
        val target = sheet.confirmTarget() ?: return
        if (moveJob?.isActive == true) return
        sheet.clearError()
        moveJob = scope.launch {
            try {
                withContext(dispatcher) {
                    if (isInsideMovedFolders(target.id, folderIds)) return@withContext
                    val toMove = bookmarks.getBookmarksById(bookmarkIds)
                        .filter { it.folderId != target.id }
                        .map { it.id }
                    val foldersToMove = folderIds
                        .filter { it != HOME_FOLDER_ID && it != target.id }
                        .map { folders.getFolderById(it) }
                        .filter { it.parentId != target.id }
                    if (toMove.isNotEmpty()) {
                        bookmarks.moveBookmarks(toMove, target.id)
                    }
                    if (foldersToMove.isNotEmpty()) {
                        folders.updateFolders(foldersToMove.map { it.copy(parentId = target.id) })
                    }
                }
                sheet.dismiss()
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FolderMoveController", "move failed", e)
                sheet.showError(SheetError.MoveFailed)
            }
        }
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

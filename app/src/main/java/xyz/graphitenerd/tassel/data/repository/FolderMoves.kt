package xyz.graphitenerd.tassel.data.repository

import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/**
 * What a move did to each bookmark, and where each moved folder ([folderParents]) was before it, by
 * id, so the move can be undone.
 */
data class MovedItems(
    val bookmarks: List<BookmarkChange>,
    val folderParents: Map<Long, Long>
) {
    val isEmpty: Boolean get() = bookmarks.isEmpty() && folderParents.isEmpty()
}

/**
 * The rules of moving bookmarks and folders between folders, and of undoing a move: no folder
 * moves into itself or below itself, Home never moves, items already in the target stay, and an
 * undo whose earlier folder is gone puts the item in Home.
 */
class FolderMoves(
    private val bookmarks: IBookmarkRepository,
    private val folders: IFolderRepository
) {
    /**
     * Moves [bookmarkIds] and [folderIds] into [targetId] and returns where each moved item was;
     * null when [targetId] is one of [folderIds] or inside one of them, which moves nothing.
     */
    suspend fun move(bookmarkIds: List<Long>, folderIds: List<Long>, targetId: Long): MovedItems? {
        if (isInsideMovedFolders(targetId, folderIds)) return null
        val toMove = bookmarks.getBookmarksById(bookmarkIds)
            .filter { (it.folderId ?: HOME_FOLDER_ID) != targetId }
        val foldersToMove = folderIds
            .filter { it != HOME_FOLDER_ID && it != targetId }
            .map { folders.getFolderById(it) }
            .filter { it.parentId != targetId }
        if (toMove.isNotEmpty()) bookmarks.moveBookmarks(toMove.map { it.id }, targetId)
        val after = bookmarks.getBookmarksById(toMove.map { it.id }).associateBy { it.id }
        if (foldersToMove.isNotEmpty()) folders.moveFolders(foldersToMove.map { it.id }, targetId)
        return MovedItems(
            bookmarks = toMove.mapNotNull { row -> after[row.id]?.let { BookmarkChange(row, it) } },
            folderParents = foldersToMove.associate { it.id to (it.parentId ?: HOME_FOLDER_ID) }
        )
    }

    /**
     * Puts each item of [moved] back where it was, and returns how many bookmarks went to Home
     * because their earlier folder no longer exists. A folder whose earlier parent is gone goes
     * to Home too.
     */
    suspend fun undo(moved: MovedItems): Int {
        val existing = folders.getFolders().mapTo(HashSet()) { it.id }
        existing += HOME_FOLDER_ID
        if (moved.bookmarks.isNotEmpty()) bookmarks.undoChanges(moved.bookmarks)
        moved.folderParents.entries
            .filter { it.key in existing }
            .groupBy({ if (it.value in existing) it.value else HOME_FOLDER_ID }, { it.key })
            .forEach { (previous, ids) -> folders.moveFolders(ids, previous) }
        return moved.bookmarks.count { (it.before.folderId ?: HOME_FOLDER_ID) !in existing }
    }

    /** True when [targetId] is one of [folderIds] or inside one of them, where a folder cannot move. */
    private suspend fun isInsideMovedFolders(targetId: Long, folderIds: List<Long>): Boolean {
        if (folderIds.isEmpty()) return false
        var id: Long? = targetId
        var depth = 0
        while (id != null && depth++ < MAX_MOVE_DEPTH) {
            if (id in folderIds) return true
            id = folders.getFolderById(id).parentId
        }
        return false
    }
}

/** The deepest folder chain the cycle check walks. */
private const val MAX_MOVE_DEPTH = 64

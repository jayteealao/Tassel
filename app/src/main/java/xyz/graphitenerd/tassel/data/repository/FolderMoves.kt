package xyz.graphitenerd.tassel.data.repository

import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/**
 * Where each moved bookmark ([bookmarkFolders]) and each moved folder ([folderParents]) was before
 * a move, by id, so the move can be undone.
 */
data class MovedItems(
    val bookmarkFolders: Map<Long, Long>,
    val folderParents: Map<Long, Long>
) {
    val isEmpty: Boolean get() = bookmarkFolders.isEmpty() && folderParents.isEmpty()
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
        val toMove = bookmarks.getBookmarksById(bookmarkIds).filter { it.folderId != targetId }
        val foldersToMove = folderIds
            .filter { it != HOME_FOLDER_ID && it != targetId }
            .map { folders.getFolderById(it) }
            .filter { it.parentId != targetId }
        // Where each item was, read before the write changes it.
        val moved = MovedItems(
            bookmarkFolders = toMove.associate { it.id to (it.folderId ?: HOME_FOLDER_ID) },
            folderParents = foldersToMove.associate { it.id to (it.parentId ?: HOME_FOLDER_ID) }
        )
        if (toMove.isNotEmpty()) bookmarks.moveBookmarks(toMove.map { it.id }, targetId)
        if (foldersToMove.isNotEmpty()) {
            folders.updateFolders(foldersToMove.map { it.copy(parentId = targetId) })
        }
        return moved
    }

    /**
     * Puts each item of [moved] back where it was, and returns how many bookmarks went to Home
     * because their earlier folder no longer exists. A folder whose earlier parent is gone goes
     * to Home too.
     */
    suspend fun undo(moved: MovedItems): Int {
        val existing = folders.getFolders().mapTo(HashSet()) { it.id }
        existing += HOME_FOLDER_ID
        var fellBack = 0
        moved.bookmarkFolders.entries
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
        if (moved.folderParents.isNotEmpty()) {
            val back = moved.folderParents.keys.filter { it in existing }.map { folders.getFolderById(it) }
            folders.updateFolders(
                back.map { folder ->
                    val previous = moved.folderParents.getValue(folder.id)
                    folder.copy(parentId = if (previous in existing) previous else HOME_FOLDER_ID)
                }
            )
        }
        return fellBack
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

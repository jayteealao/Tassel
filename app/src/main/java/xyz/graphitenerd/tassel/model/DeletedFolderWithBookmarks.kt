package xyz.graphitenerd.tassel.model

/**
 * Represents a folder and its contents that were deleted, for undo support.
 *
 * @property subfolders The folders that were inside it, moved up to its parent by the delete
 */
data class DeletedFolderWithBookmarks(
    val folder: BookmarkFolder,
    val bookmarks: List<Bookmark>,
    val subfolders: List<BookmarkFolder> = emptyList()
)

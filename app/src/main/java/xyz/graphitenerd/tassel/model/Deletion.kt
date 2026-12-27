package xyz.graphitenerd.tassel.model

/** What one delete took from the phone, so that its Undo can bring all of it back. */
class Deletion(val bookmarks: List<Bookmark>, val folders: List<DeletedFolder> = emptyList()) {
    val size: Int get() = bookmarks.size + folders.size
}

/**
 * A deleted folder.
 *
 * @property moved The bookmarks that were in it, moved up to its parent by the delete
 * @property subfolders The folders that were in it, as they were before they moved up in the same way
 */
class DeletedFolder(
    val folder: BookmarkFolder,
    val moved: List<BookmarkChange>,
    val subfolders: List<BookmarkFolder>
) {
    /** Where the content went. */
    val movedTo: Long get() = folder.parentId ?: HOME_FOLDER_ID
}

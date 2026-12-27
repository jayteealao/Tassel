package xyz.graphitenerd.tassel.service

import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder

interface StorageService {
    fun isUserSet(): Boolean

    suspend fun syncBookmarksToFirebase(
        getLocalBookmark: suspend (Long) -> List<Bookmark>,
        onError: (Throwable) -> Unit
    )

    fun syncBookmarksFromFirebase(
        onError: (Throwable) -> Unit = {},
        onResult: (List<Bookmark>) -> Unit
    )

    fun syncFoldersFromFirebase(
        onError: (Throwable) -> Unit = {},
        onResult: (List<BookmarkFolder>) -> Unit
    )

    suspend fun syncFoldersToCloud(folders: List<BookmarkFolder>)

    suspend fun saveBookmark(bookmark: Bookmark, onSuccess: (Bookmark) -> Unit = {})
    fun setUserId(userId: String)
    suspend fun saveFolder(folder: BookmarkFolder)
}

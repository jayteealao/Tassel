package xyz.graphitenerd.tassel.data.repository

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.data.BookmarkId
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount

interface IBookmarkRepository {
    fun getAllBookmarks(): Flow<List<Bookmark>>
    suspend fun getAllBookmarkIds(): List<Long>

    /**
     * The bookmarks whose url, title, description or link contains [query], newest first, again
     * after each change. A blank query matches every bookmark. The database folds case for the
     * letters A to Z only: "rust" finds "Rust", but "zürich" does not find "ZÜRICH". At most
     * [limit] bookmarks come back, so a broad query never loads the whole table.
     */
    fun observeSearch(query: String, limit: Int = SEARCH_RESULT_LIMIT): Flow<List<Bookmark>>
    fun countBookmarks(): Flow<Int>
    suspend fun addBookmark(bookmark: Bookmark): Long
    fun getRecentBookmarks(): Flow<List<Bookmark>>
    suspend fun getBookmarkById(id: Long): Bookmark

    /** The bookmark stored under the link [rawUrl], or null when there is none. */
    suspend fun getBookmarkByUrl(rawUrl: String): Bookmark?
    suspend fun getBookmarksById(ids: List<Long>): List<Bookmark>
    suspend fun getLastSavedBookmark(time: Long): List<Bookmark>
    fun getBookmarksByFolders(id: Long): Flow<List<Bookmark>>
    suspend fun getBookmarksByFolderId(folderId: Long): List<Bookmark>
    fun syncBookmarksToCloud()
    suspend fun saveBookmarkToCloud(bookmark: Bookmark) // TODO: move sync to service
    suspend fun saveAndSyncBookmark(bookmark: Bookmark)
    suspend fun syncUnsyncedBookmarks()
    fun syncBookmarksFromCloud(onComplete: () -> Unit = {})
    fun bookmarksPagingData(): Flow<PagingData<Bookmark>>
    suspend fun deleteBookmark(bookmarks: List<Bookmark>)
    suspend fun deleteBookmark(bookmarkIds: Array<BookmarkId>)
    suspend fun addBookmarks(bookmarks: List<Bookmark>)

    /**
     * Moves one bookmark to [folderId] on this phone and marks it unsynced. It sends nothing to the
     * cloud itself: the caller uploads the final bookmark when it is done, so a move that is then
     * undone never reaches the cloud.
     */
    suspend fun updateBookmarkFolder(bookmarkId: Long, folderId: Long)

    /** Moves the bookmarks [ids] into [folderId] in one statement and returns how many moved. */
    suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int

    // Smart Collections
    fun getSmartCollectionBookmarks(collection: SmartCollection): Flow<PagingData<Bookmark>>
    fun getSmartCollectionCount(collection: SmartCollection): Flow<Int>
    fun getSmartCollectionsWithCounts(): Flow<List<SmartCollectionWithCount>>
    fun updateReadStatus(url: String, isRead: Boolean)
    fun updateFavoriteStatus(url: String, isFavorite: Boolean)
    fun incrementOpenCount(url: String, timestamp: Long = System.currentTimeMillis())
}

/** The most bookmarks one search shows; the count line says when a search reached it. */
const val SEARCH_RESULT_LIMIT = 200

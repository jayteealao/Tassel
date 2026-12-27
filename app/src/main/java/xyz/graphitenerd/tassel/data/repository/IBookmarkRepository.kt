package xyz.graphitenerd.tassel.data.repository

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.model.Unsent

interface IBookmarkRepository {
    suspend fun getAllBookmarkIds(): List<Long>

    /**
     * The bookmarks whose url, title, description or link contains [query], newest first, again
     * after each change. A blank query matches every bookmark. The database folds case for the
     * letters A to Z only: "rust" finds "Rust", but "zürich" does not find "ZÜRICH". At most
     * [limit] bookmarks come back, so a broad query never loads the whole table.
     */
    fun observeSearch(query: String, limit: Int = SEARCH_RESULT_LIMIT): Flow<List<Bookmark>>

    /** Stores [bookmark] just as it is; a change that a person makes goes through [saveBookmark]. */
    suspend fun addBookmark(bookmark: Bookmark): Long

    /**
     * Stores [bookmark] as changed now, in the place of the one with its id or its link, and marks it
     * to be sent. [sendToCloud] sends it.
     */
    suspend fun saveBookmark(bookmark: Bookmark)

    /**
     * Stores [bookmark] unless another one has its link: that one stays as it is, and is returned. Both
     * are one step. With [isNew] it is a new link, as in [saveAgain], otherwise a changed bookmark, as
     * in [saveBookmark].
     */
    suspend fun saveIfFree(bookmark: Bookmark, isNew: Boolean): Bookmark?

    /**
     * Stores what [change] makes of bookmark [id] as it is now, in one step. When another bookmark of
     * the same link took the place of [shown], the one that the person saw, that one is changed.
     * Returns the bookmark that has the changed link already; then nothing is stored.
     */
    suspend fun edit(id: Long, shown: Bookmark?, change: (Bookmark) -> Bookmark): Bookmark?

    /**
     * The bookmark that has the link [rawUrl] already, or null when there is none. Somebody saves that
     * link now, so a delete that another phone made before does not take it. [sendToCloud] sends that.
     */
    suspend fun saveAgain(rawUrl: String): Bookmark?

    /**
     * Fills in the page preview of bookmark [id]; that is no change, so it beats no change. Returns
     * the bookmark before and after it, or null when the bookmark is gone.
     */
    suspend fun fillIn(id: Long, fill: (Bookmark) -> Bookmark): BookmarkChange?

    /**
     * Takes [changes] back, also in the cloud if one got there, but nothing that was changed later;
     * see [BookmarkChange.undone].
     */
    suspend fun undoChanges(changes: List<BookmarkChange>)

    /** Sends all that waits to the signed-in account, in the background; signed out, it stays. */
    fun sendToCloud()

    /**
     * Runs [signIn], then brings in the bookmarks and folders of that account. When the phone still
     * holds those of another account, they go first; [mayLose] is asked before anything goes that is
     * not known to be in the cloud of the other account. Returns false, and signs out again
     * with everything in place, when the answer is no or when the cloud could not be loaded.
     */
    suspend fun loadFromCloud(
        mayLose: suspend (Unsent) -> Boolean,
        signIn: suspend () -> Unit
    ): Boolean

    /**
     * Sends what waits, removes all bookmarks and folders from this phone and signs out. [mayLose] is
     * asked before anything goes that the cloud does not have; when the answer is no, the person
     * stays signed in with everything in place, and this returns false. The Undo of a delete that
     * is still open has passed then.
     */
    suspend fun signOut(mayLose: suspend (Unsent) -> Boolean): Boolean

    /** Emits when the Undo of every delete has passed at once, so that no message offers it. */
    val undosPassed: Flow<Unit>

    suspend fun getBookmarkById(id: Long): Bookmark

    suspend fun getBookmarksById(ids: List<Long>): List<Bookmark>
    fun getBookmarksByFolders(id: Long): Flow<List<Bookmark>>
    fun bookmarksPagingData(): Flow<PagingData<Bookmark>>

    /**
     * Deletes the bookmarks [bookmarkIds] and the folders [folderIds] on this phone, all or nothing;
     * what is in a folder moves up to its parent, and Home is never deleted. The cloud copies stay
     * until [deleteStands], or until the app was closed.
     */
    suspend fun delete(bookmarkIds: List<Long>, folderIds: List<Long> = emptyList()): Deletion

    /**
     * Brings back all of [deletion], or nothing and calls [onFailed]. It goes on when the screen is
     * gone. A bookmark whose folder no longer exists comes back in Home.
     */
    fun undoDelete(deletion: Deletion, onFailed: () -> Unit)

    /**
     * Takes back that bookmark [id] was saved just now, without an Undo. When another phone saved the
     * same link, its bookmark stays, here and in the cloud.
     */
    suspend fun takeBackSave(id: Long)

    /** The Undo of [deletion] has passed: the cloud copies go too, now or when there is a connection. */
    fun deleteStands(deletion: Deletion)

    /**
     * Moves one bookmark to [folderId] on this phone and marks it unsynced. When a sign-in put
     * another bookmark of its [link] in its place, that one moves. It sends nothing to the cloud
     * itself: the caller sends the final bookmark when it is done, so a move that is then undone
     * never reaches the cloud. Returns the bookmark before and after the move, or null when there is
     * none.
     */
    suspend fun updateBookmarkFolder(
        bookmarkId: Long,
        link: String,
        folderId: Long
    ): BookmarkChange?

    /**
     * Moves the bookmarks [ids] into [folderId] in one statement and returns how many moved. One that
     * is there already does not count, and stays as it is.
     */
    suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int

    // Smart Collections
    fun getSmartCollectionBookmarks(collection: SmartCollection): Flow<PagingData<Bookmark>>
    fun getSmartCollectionCount(collection: SmartCollection): Flow<Int>
    fun getSmartCollectionsWithCounts(): Flow<List<SmartCollectionWithCount>>
    fun updateFavoriteStatus(url: String, isFavorite: Boolean)
    fun incrementOpenCount(url: String, timestamp: Long = System.currentTimeMillis())
}

/** The most bookmarks one search shows; the count line says when a search reached it. */
const val SEARCH_RESULT_LIMIT = 200

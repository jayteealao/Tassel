package xyz.graphitenerd.tassel.data

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.model.Bookmark

@Dao
interface BookmarkDao {

    @Upsert
    suspend fun addBookmark(bookmark: Bookmark): Long

    @Upsert
    suspend fun addBookmarks(bookmarks: List<Bookmark>)

    @Delete
    suspend fun deleteBookmark(bookmarks: List<Bookmark>)

    @Delete(entity = Bookmark::class)
    suspend fun deleteBookmark(vararg bookmarkIds: BookmarkId)

    @Query("SELECT * FROM bookmark WHERE synced = 0")
    suspend fun getUnsyncedBookmarks(): List<Bookmark>

    @Query("SELECT * FROM bookmark")
    fun getAllBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT id FROM bookmark")
    suspend fun getAllBookmarkIds(): List<Long>

    @Query("SELECT * FROM bookmark ORDER BY creation_date DESC LIMIT 20")
    fun getRecentBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmark WHERE creation_date > :time ORDER BY creation_date DESC")
    suspend fun getLastSavedBookmark(time: Long): List<Bookmark>

    @Query("SELECT * FROM bookmark WHERE id = :id")
    suspend fun getBookmarkById(id: Long): Bookmark

    /** The bookmark stored under the link [rawUrl], or null when there is none. */
    @Query("SELECT * FROM bookmark WHERE rawUrl = :rawUrl LIMIT 1")
    suspend fun getBookmarkByUrl(rawUrl: String): Bookmark?

    @Query("SELECT * FROM bookmark WHERE id IN (:ids)")
    suspend fun getBookmarksById(ids: List<Long>): List<Bookmark>

    @Query(
        """
        SELECT * FROM bookmark
        WHERE url LIKE '%' || :search || '%'
        OR title LIKE '%' || :search || '%'
        OR `desc` LIKE '%' || :search || '%'
        OR rawUrl LIKE '%' || :search || '%'
    """
    )
    suspend fun searchBookmarks(search: String): List<Bookmark>

    /**
     * Every bookmark whose url, title, description or link matches [pattern], newest first.
     * [pattern] is a `LIKE` pattern whose literal `%`, `_` and `\` are escaped with `\`.
     * SQLite's `LIKE` ignores case for the ASCII letters only, so other letters match only in the
     * case typed. At most [limit] rows come back. The Flow emits again after each change of the
     * table.
     */
    @Query(
        """
        SELECT * FROM bookmark
        WHERE url LIKE :pattern ESCAPE '\'
        OR title LIKE :pattern ESCAPE '\'
        OR `desc` LIKE :pattern ESCAPE '\'
        OR rawUrl LIKE :pattern ESCAPE '\'
        ORDER BY creation_date DESC
        LIMIT :limit
    """
    )
    fun observeSearch(pattern: String, limit: Int): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmark WHERE folderId = :folderId ORDER BY creation_date DESC")
    fun getBookmarksByFolder(folderId: Long): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmark WHERE folderId = :folderId ORDER BY creation_date DESC")
    suspend fun getBookmarksByFolderId(folderId: Long): List<Bookmark>

    @Query("SELECT count(*) FROM bookmark")
    fun countBookmarks(): Flow<Int>

    @Query("SELECT * FROM bookmark ORDER BY creation_date DESC")
    fun bookmarksPagingSource(): PagingSource<Int, Bookmark>

    // Smart Collections Queries

    @Query("SELECT * FROM bookmark WHERE isRead = 0 ORDER BY creation_date DESC")
    fun getUnreadBookmarks(): PagingSource<Int, Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE isRead = 0")
    fun countUnreadBookmarks(): Flow<Int>

    @Query("SELECT * FROM bookmark WHERE creation_date > :timestamp ORDER BY creation_date DESC")
    fun getRecentlyAddedBookmarks(timestamp: Long): PagingSource<Int, Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE creation_date > :timestamp")
    fun countRecentlyAddedBookmarks(timestamp: Long): Flow<Int>

    @Query("SELECT * FROM bookmark WHERE isFavorite = 1 ORDER BY creation_date DESC")
    fun getFavoriteBookmarks(): PagingSource<Int, Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE isFavorite = 1")
    fun countFavoriteBookmarks(): Flow<Int>

    @Query(
        "SELECT * FROM bookmark WHERE openCount > 0 ORDER BY openCount DESC, last_opened DESC LIMIT :limit"
    )
    fun getMostVisitedBookmarks(limit: Int = 50): PagingSource<Int, Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE openCount > 0")
    fun countMostVisitedBookmarks(): Flow<Int>

    @Query("SELECT * FROM bookmark WHERE mediaType LIKE '%video%' ORDER BY creation_date DESC")
    fun getVideoBookmarks(): PagingSource<Int, Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE mediaType LIKE '%video%'")
    fun countVideoBookmarks(): Flow<Int>

    @Query("SELECT * FROM bookmark WHERE last_opened > :timestamp ORDER BY last_opened DESC")
    fun getRecentlyViewedBookmarks(timestamp: Long): PagingSource<Int, Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE last_opened > :timestamp")
    fun countRecentlyViewedBookmarks(timestamp: Long): Flow<Int>

    /**
     * Moves every listed bookmark in one statement, so a move is all or nothing. The moved rows
     * are marked unsynced, so the next sync sends the move to the cloud.
     */
    @Query("UPDATE bookmark SET folderId = :folderId, synced = 0 WHERE id IN (:ids)")
    suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int

    @Query("UPDATE bookmark SET isRead = :isRead WHERE rawUrl = :url")
    suspend fun updateReadStatus(url: String, isRead: Boolean)

    @Query("UPDATE bookmark SET isFavorite = :isFavorite WHERE rawUrl = :url")
    suspend fun updateFavoriteStatus(url: String, isFavorite: Boolean)

    /** Counts an open of the bookmark at [url]; an opened bookmark is read, so it leaves Read later. */
    @Query(
        "UPDATE bookmark SET openCount = openCount + 1, last_opened = :timestamp, isRead = 1 " +
            "WHERE rawUrl = :url"
    )
    suspend fun incrementOpenCount(url: String, timestamp: Long = System.currentTimeMillis())
}

data class BookmarkId(val id: Long)

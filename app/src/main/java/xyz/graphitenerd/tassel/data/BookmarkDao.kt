package xyz.graphitenerd.tassel.data

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

@Dao
interface BookmarkDao {

    @Upsert
    suspend fun addBookmark(bookmark: Bookmark): Long

    @Upsert
    suspend fun addBookmarks(bookmarks: List<Bookmark>)

    /** Deletes the bookmarks stored under [links] in one statement. */
    @Query("DELETE FROM bookmark WHERE rawUrl IN (:links)")
    suspend fun deleteBookmarks(links: List<String>)

    /**
     * Stores [bookmark] as changed by a person at [now], under its link and its id: the row that had
     * its id with another link goes, and a link that is stored already keeps the id that it has. A
     * save that changes nothing leaves the stored row, and its time, alone.
     */
    @Transaction
    suspend fun saveChange(bookmark: Bookmark, now: Long) {
        val sameLink = getBookmarkByUrl(bookmark.rawUrl)
        val oldLink = getBookmarksById(listOf(bookmark.id)).filter { it.rawUrl != bookmark.rawUrl }
        if (oldLink.isEmpty() && sameLink?.content() == bookmark.content()) return
        // Later than every version known here, also when the clock of the phone is behind.
        val known = (oldLink + listOfNotNull(sameLink, bookmark)).maxOf { it.lastWanted() }
        // It can have been opened since [bookmark] was read.
        val opened = (oldLink + listOfNotNull(sameLink)).fold(bookmark) { all, row ->
            all.withOpensOf(row)
        }
        addBookmark(
            opened.copy(
                id = sameLink?.id ?: bookmark.id,
                changedAt = maxOf(now, known + 1),
                synced = false,
                cloudOf = (sameLink ?: oldLink.firstOrNull())?.cloudOf,
                linkDownloaded = sameLink?.linkDownloaded ?: false,
                joined = sameLink?.joined ?: false,
                asSaved = sameLink != null && sameLink.asSaved &&
                    sameLink.copy(folderId = bookmark.folderId).content() == bookmark.content()
            )
        )
        deleteBookmarks(oldLink.map { it.rawUrl })
    }

    /**
     * Stores [bookmark] unless another bookmark has its link: that one stays, and is returned as it
     * was. The look and the write are one step, so a download cannot bring the link in between. With
     * [isNew] it is a save of a new link, see [saveAgain], otherwise a change of the bookmark, see
     * [saveChange].
     */
    @Transaction
    suspend fun saveIfFree(bookmark: Bookmark, isNew: Boolean, now: Long): Bookmark? {
        val taken =
            if (isNew) saveAgain(bookmark.rawUrl, now) else getBookmarkByUrl(bookmark.rawUrl)
        if (taken != null && (isNew || taken.id != bookmark.id)) return taken
        if (isNew) {
            addBookmark(bookmark.copy(synced = false, changedAt = null, asSaved = true))
        } else {
            saveChange(bookmark, now)
        }
        return null
    }

    /**
     * Stores what [change] makes of bookmark [id] as it is now, like [saveIfFree]. A download can have
     * put another bookmark of the same link in the place of [shown], the one that the person saw: then
     * that one is changed. When both are gone, [shown] comes back with the change.
     */
    @Transaction
    suspend fun edit(
        id: Long,
        shown: Bookmark?,
        now: Long,
        change: (Bookmark) -> Bookmark
    ): Bookmark? {
        val row = getBookmarksById(listOf(id)).firstOrNull()
            ?: shown?.let { getBookmarkByUrl(it.rawUrl) ?: it }
            ?: getBookmarkById(id)
        return saveIfFree(change(row), isNew = false, now)
    }

    /**
     * Notes that somebody saves the link [rawUrl] at [now], when a bookmark has it already, and returns
     * that one as it was; null when there is none. Another phone can have deleted it before, and its
     * delete can arrive later.
     */
    @Transaction
    suspend fun saveAgain(rawUrl: String, now: Long): Bookmark? {
        val row = getBookmarkByUrl(rawUrl) ?: return null
        // One that is not proven keeps its mark, or it would count as newer than its cloud copy.
        val unproven = row.hasUnprovenMark()
        addBookmark(
            row.copy(
                savedAgainAt = maxOf(now, row.lastWanted()),
                synced = unproven,
                openWaits = row.openWaits || unproven
            )
        )
        return row
    }

    /**
     * Fills in what the page of bookmark [id] says, and returns the row before and after; null when
     * the bookmark is gone, as it stays gone. Nobody changed anything, so it is no newer than it was,
     * but it has to be sent. One with an unproven mark keeps that, or its content would replace a
     * cloud copy that can be newer: only a cloud without it takes it.
     */
    @Transaction
    suspend fun fillIn(id: Long, fill: (Bookmark) -> Bookmark): BookmarkChange? {
        val row = getBookmarksById(listOf(id)).firstOrNull() ?: return null
        val filled = fill(row)
        if (filled.content() == row.content()) return BookmarkChange(row, row)
        val unproven = row.hasUnprovenMark()
        val stored = filled.copy(synced = unproven, openWaits = row.openWaits || unproven)
        addBookmark(stored)
        return BookmarkChange(row, stored)
    }

    /**
     * Moves bookmark [id] to [folderId], or the one of [link] when a download put that in its place.
     * Returns the row before and after; null when neither is here.
     */
    @Transaction
    suspend fun moveSaved(id: Long, link: String, folderId: Long, now: Long): BookmarkChange? {
        val row = getBookmarksById(listOf(id)).firstOrNull()
            ?: getBookmarkByUrl(link)
            ?: return null
        moveBookmarks(listOf(row.id), folderId, now)
        return BookmarkChange(row, getBookmarkById(row.id))
    }

    /** Takes [changes] back; see [BookmarkChange.undone]. With [compare], each is sent, to be compared. */
    @Transaction
    suspend fun undoChanges(
        changes: List<BookmarkChange>,
        neverSent: Boolean = false,
        compare: Boolean = false
    ) {
        val rows = getBookmarksById(changes.map { it.before.id }).associateBy { it.id }
        val folders = getFolderIds().toSet()
        addBookmarks(
            changes.mapNotNull { change ->
                rows[change.before.id]?.let { change.undone(it, folders, neverSent) }
            }.map { if (compare) it.copy(openWaits = true) else it }
        )
    }

    @Query("SELECT id FROM bookmark_folder")
    suspend fun getFolderIds(): List<Long>

    /** What has to be sent, without the bookmarks in a folder that the cloud does not have yet. */
    @Query(
        """
        SELECT b.* FROM bookmark b LEFT JOIN bookmark_folder f ON f.id = b.folderId
        WHERE (b.synced = 0 OR b.open_waits = 1)
        AND (b.folderId IS NULL OR b.folderId = $HOME_FOLDER_ID OR f.cloud_of IS NOT NULL)
    """
    )
    suspend fun getWaitingBookmarks(): List<Bookmark>

    /** The bookmarks with one of [ids] or under one of [links]. */
    @Query("SELECT * FROM bookmark WHERE id IN (:ids) OR rawUrl IN (:links)")
    suspend fun getMatchingBookmarks(ids: List<Long>, links: List<String>): List<Bookmark>

    /** The bookmarks that count as sent, or as known to a cloud. */
    @Query("SELECT id FROM bookmark WHERE synced = 1 OR cloud_of IS NOT NULL")
    suspend fun getSentBookmarkIds(): List<Long>

    /**
     * The bookmarks that the cloud of [account] is known to have held and that nobody has changed
     * since; see also [Bookmark.neverChanged]. One without a link is left out, as a download never
     * holds it.
     */
    @Query(
        """
        SELECT id FROM bookmark WHERE cloud_of = :account AND TRIM(rawUrl) != ''
        AND (synced = 1 OR (as_saved = 1 AND changed_at IS NULL AND saved_again_at IS NULL))
    """
    )
    suspend fun getUnchangedSince(account: String): List<Long>

    /** The bookmarks that would be lost with this phone: with something to send, or in no known cloud. */
    @Query("SELECT id FROM bookmark WHERE synced = 0 OR open_waits = 1 OR cloud_of IS NULL")
    suspend fun getUnsentIds(): List<Long>

    /** The bookmarks that count as sent only by the mark of an earlier version, which proves nothing. */
    @Query("SELECT id FROM bookmark WHERE synced = 1 AND cloud_of IS NULL")
    suspend fun getUnprovenIds(): List<Long>

    /** Empties the phone; this is no delete, so nothing is noted for the cloud. */
    @Query("DELETE FROM bookmark")
    suspend fun removeAll()

    @Query("DELETE FROM bookmark WHERE id IN (:ids)")
    suspend fun deleteBookmarksById(ids: List<Long>)

    /** The cloud does not have the bookmarks [ids]: they wait to be sent. */
    @Query(
        "UPDATE bookmark SET synced = 0, cloud_of = NULL, link_downloaded = 0, joined = 0 " +
            "WHERE id IN (:ids)"
    )
    suspend fun markWaiting(ids: List<Long>)

    @Query("SELECT id FROM bookmark")
    suspend fun getAllBookmarkIds(): List<Long>

    @Query("SELECT * FROM bookmark WHERE id = :id")
    suspend fun getBookmarkById(id: Long): Bookmark

    /** The bookmark stored under the link [rawUrl], or null when there is none. */
    @Query("SELECT * FROM bookmark WHERE rawUrl = :rawUrl LIMIT 1")
    suspend fun getBookmarkByUrl(rawUrl: String): Bookmark?

    @Query("SELECT * FROM bookmark WHERE id IN (:ids)")
    suspend fun getBookmarksById(ids: List<Long>): List<Bookmark>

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

    @Query("SELECT * FROM bookmark WHERE mediaType LIKE '%video%' ORDER BY creation_date DESC")
    fun getVideoBookmarks(): PagingSource<Int, Bookmark>

    @Query("SELECT COUNT(*) FROM bookmark WHERE mediaType LIKE '%video%'")
    fun countVideoBookmarks(): Flow<Int>

    /**
     * Moves every listed bookmark in one statement, so a move is all or nothing. A move is a change
     * made at [now], and waits to be sent; a bookmark that is in [folderId] already does not change.
     */
    @Query(
        "UPDATE bookmark SET folderId = :folderId, $CHANGED WHERE id IN (:ids) " +
            "AND COALESCE(folderId, $HOME_FOLDER_ID) != :folderId"
    )
    suspend fun moveBookmarks(ids: List<Long>, folderId: Long, now: Long): Int

    @Query(
        "UPDATE bookmark SET isFavorite = :isFavorite, as_saved = 0, $CHANGED " +
            "WHERE rawUrl = :url AND isFavorite != :isFavorite"
    )
    suspend fun updateFavoriteStatus(url: String, isFavorite: Boolean, now: Long)

    /**
     * Counts an open of the bookmark at [url]; an opened bookmark is read, so it leaves Read later.
     * An open is no change of the bookmark, so it never beats an edit made elsewhere.
     */
    @Query(
        "UPDATE bookmark SET openCount = openCount + 1, last_opened = :timestamp, isRead = 1, " +
            "open_waits = 1 WHERE rawUrl = :url"
    )
    suspend fun incrementOpenCount(url: String, timestamp: Long = System.currentTimeMillis())

    private companion object {
        /** A change made at `:now`, later than the last one also when the clock is behind. */
        const val CHANGED =
            "changed_at = MAX(:now, COALESCE(changed_at, creation_date) + 1), synced = 0"
    }
}

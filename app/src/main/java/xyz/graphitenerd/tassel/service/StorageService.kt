package xyz.graphitenerd.tassel.service

import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder

/** The cloud copy of the signed-in person. Every function throws when the cloud does not answer. */
interface StorageService {
    suspend fun loadBookmarks(): List<Bookmark>

    suspend fun loadFolders(): List<BookmarkFolder>

    /**
     * Reads the bookmark stored under [id], or null, and stores what [change] makes of it, with no
     * other phone in between. [change] can run more than once; null leaves the cloud as it is.
     */
    suspend fun updateBookmark(id: Long, change: (Bookmark?) -> Bookmark?)

    /** The ids under which the cloud has a bookmark with the link [rawUrl]. */
    suspend fun findBookmarks(rawUrl: String): List<Long>

    /**
     * Deletes the bookmark stored under [id] when [wanted] says so of the copy that the cloud has
     * now, and returns that copy when it stays.
     */
    suspend fun deleteBookmark(id: Long, wanted: (Bookmark) -> Boolean): Bookmark?

    /** Deletes the folder stored under [id] when [wanted] says so of the copy that the cloud has. */
    suspend fun deleteFolder(id: Long, wanted: (BookmarkFolder) -> Boolean)

    /** Like [updateBookmark], for the folder stored under [id]. */
    suspend fun updateFolder(id: Long, change: (BookmarkFolder?) -> BookmarkFolder?)
}

package xyz.graphitenerd.tassel.service

import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder

/**
 * The cloud copy of the signed-in person. Every function throws when the cloud does not answer. A
 * write whose caller was cancelled is not tried again, but a commit that is on its way can still
 * arrive.
 */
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

    /** Whether the cloud has any bookmark in the folder [folderId]. It asks for one document only. */
    suspend fun hasBookmarkIn(folderId: Long): Boolean

    /**
     * Deletes the bookmark stored under [id] when [wanted] says so of the copy that the cloud has
     * now.
     */
    suspend fun deleteBookmark(id: Long, wanted: (Bookmark) -> Boolean): CloudDelete<Bookmark>

    /** Deletes the folder stored under [id] when [wanted] says so of the copy that the cloud has. */
    suspend fun deleteFolder(
        id: Long,
        wanted: (BookmarkFolder) -> Boolean
    ): CloudDelete<BookmarkFolder>

    /** Like [updateBookmark], for the folder stored under [id]. */
    suspend fun updateFolder(id: Long, change: (BookmarkFolder?) -> BookmarkFolder?)
}

/**
 * How a delete ended.
 *
 * @property kept The copy that stays, or null
 * @property found Whether there was a document at all
 * @property upload How the earlier uploads of the same document by this process ended
 */
class CloudDelete<out T : Any>(val kept: T?, val found: Boolean, val upload: UploadEnd)

/** Whether an upload can still arrive in the cloud. */
enum class UploadEnd {
    /** There is none, or the cloud has answered. */
    Known,

    /** It has ended without an answer to a commit: the cloud can have got that one, or get it. */
    Unknown,

    /** It still runs, although its caller may be gone. */
    Running
}

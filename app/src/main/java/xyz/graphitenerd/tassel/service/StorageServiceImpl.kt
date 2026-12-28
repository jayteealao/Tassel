package xyz.graphitenerd.tassel.service

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.tasks.await
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/** The cloud copy in Firestore. The account is asked at each call, so it is never an earlier one. */
@Singleton
class StorageServiceImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val accounts: AccountService
) : StorageService {

    private fun collection(name: String): CollectionReference =
        firestore.collection("UserData").document(accounts.getUserId()).collection(name)

    // Source.SERVER never answers from Firestore's own cache: when the connection drops, it fails.

    override suspend fun loadBookmarks(): List<Bookmark> = collection(BOOKMARKS)
        .orderBy("creationDate", Query.Direction.DESCENDING).get(Source.SERVER).await()
        .documents.mapNotNull { bookmarkFromCloud(it.id, it.data) }

    override suspend fun loadFolders(): List<BookmarkFolder> = collection(FOLDERS)
        .orderBy("parentId", Query.Direction.ASCENDING).get(Source.SERVER).await()
        .documents.mapNotNull { folderFromCloud(it.id, it.data) }

    override suspend fun updateBookmark(id: Long, change: (Bookmark?) -> Bookmark?) =
        update(BOOKMARKS, id) { stored ->
            change(bookmarkFromCloud(stored.id, stored.data))?.let(::bookmarkToCloud)
        }

    override suspend fun updateFolder(id: Long, change: (BookmarkFolder?) -> BookmarkFolder?) =
        update(FOLDERS, id) { stored ->
            change(folderFromCloud(stored.id, stored.data))?.let(::folderToCloud)
        }

    override suspend fun findBookmarks(rawUrl: String): List<Long> = collection(BOOKMARKS)
        .whereEqualTo("rawUrl", rawUrl).get(Source.SERVER).await()
        .documents.mapNotNull { it.id.toLongOrNull() }

    override suspend fun hasBookmarkIn(folderId: Long): Boolean = collection(BOOKMARKS)
        .whereEqualTo("folderId", folderId).limit(1).get(Source.SERVER).await()
        .documents.isNotEmpty()

    override suspend fun deleteBookmark(id: Long, wanted: (Bookmark) -> Boolean) =
        delete(BOOKMARKS, id, ::bookmarkFromCloud, wanted)

    override suspend fun deleteFolder(id: Long, wanted: (BookmarkFolder) -> Boolean) =
        delete(FOLDERS, id, ::folderFromCloud, wanted)

    // Firestore runs a transaction up to five times, seconds apart, and does not know that its caller
    // was cancelled. So each run looks for itself, and what a cut-off upload can still do is noted.

    /** The uploads that run, by document. */
    private val running = ConcurrentHashMap<String, Int>()

    /** The documents of which a commit got no answer. */
    private val unanswered: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun uploadOf(document: String): UploadEnd = when {
        running.containsKey(document) -> UploadEnd.Running
        document in unanswered -> UploadEnd.Unknown
        else -> UploadEnd.Known
    }

    /** Reads and deletes in one step. A document that holds nothing readable goes as well. */
    private suspend fun <T : Any> delete(
        name: String,
        id: Long,
        read: (String, Map<String, Any?>?) -> T?,
        wanted: (T) -> Boolean
    ): CloudDelete<T> {
        val document = collection(name).document(id.toString())
        val caller = currentCoroutineContext().job
        // Before the delete: an upload that ends meanwhile can have arrived after it.
        val upload = uploadOf("$name/$id")
        return firestore.runTransaction { transaction ->
            val stored = transaction.get(document)
            val kept = read(stored.id, stored.data)?.takeUnless(wanted)
            caller.ensureActive()
            if (stored.data != null && kept == null) transaction.delete(document)
            CloudDelete(kept, found = stored.data != null, upload)
        }.await()
    }

    private suspend fun update(
        name: String,
        id: Long,
        change: (DocumentSnapshot) -> Map<String, Any?>?
    ) {
        val document = collection(name).document(id.toString())
        val key = "$name/$id"
        val caller = currentCoroutineContext().job
        val commits = AtomicInteger()
        running.merge(key, 1, Int::plus)
        firestore.runTransaction { transaction ->
            val changed = change(transaction.get(document))
            caller.ensureActive()
            if (changed != null) {
                commits.incrementAndGet()
                transaction.set(document, changed)
            }
            null
        }.addOnCompleteListener(Runnable::run) { task ->
            val answered = if (task.isSuccessful) 1 else 0
            if (commits.get() > answered) unanswered += key
            running.computeIfPresent(key) { _, count -> (count - 1).takeIf { it > 0 } }
        }.await()
    }

    private companion object {
        const val BOOKMARKS = "Bookmarks"
        const val FOLDERS = "Folders"
    }
}

/**
 * The fields of a bookmark's cloud document. Earlier versions of the app read and write the same
 * documents, so the names and meanings stay; they ignore `changedAt`, `asSaved`,
 * `savedAgainAt` and `joined`.
 */
internal fun bookmarkToCloud(bookmark: Bookmark): Map<String, Any?> = mapOf(
    "id" to bookmark.id,
    "rawUrl" to bookmark.rawUrl,
    "url" to bookmark.url,
    "title" to bookmark.title,
    "desc" to bookmark.desc,
    "imageUrl" to bookmark.imageUrl,
    "name" to bookmark.name,
    "mediaType" to bookmark.mediaType,
    "favIcon" to bookmark.favIcon,
    "folderId" to bookmark.folderId,
    "creationDate" to bookmark.creationDate,
    "synced" to true,
    "read" to bookmark.isRead,
    "favorite" to bookmark.isFavorite,
    "openCount" to bookmark.openCount,
    "lastOpened" to bookmark.lastOpened,
    "changedAt" to bookmark.changedAt,
    "asSaved" to bookmark.asSaved,
    "savedAgainAt" to bookmark.savedAgainAt,
    "joined" to bookmark.joined
)

/**
 * The bookmark that cloud document [id] with fields [data] holds, or null when it has no link.
 * An absent or blank text field stays null (never the text "null"), an absent folder is Home, and
 * an absent creation date is now.
 */
internal fun bookmarkFromCloud(id: String, data: Map<String, Any?>?): Bookmark? {
    fun text(key: String) = (data?.get(key) as? String)?.takeIf { it.isNotBlank() }
    fun number(key: String) = data?.get(key).asLong()
    val rawUrl = text("rawUrl") ?: return null
    return Bookmark(
        id = id.toLongOrNull() ?: return null,
        rawUrl = rawUrl,
        url = text("url"),
        title = text("title"),
        desc = text("desc"),
        imageUrl = text("imageUrl"),
        name = text("name"),
        mediaType = text("mediaType"),
        favIcon = text("favIcon"),
        folderId = number("folderId") ?: HOME_FOLDER_ID,
        creationDate = number("creationDate") ?: System.currentTimeMillis(),
        synced = true,
        isRead = data?.get("read") == true,
        isFavorite = data?.get("favorite") == true,
        openCount = (number("openCount") ?: 0).coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
        lastOpened = number("lastOpened"),
        changedAt = number("changedAt"),
        asSaved = data?.get("asSaved") == true,
        savedAgainAt = number("savedAgainAt"),
        joined = data?.get("joined") == true
    )
}

internal fun folderToCloud(folder: BookmarkFolder): Map<String, Any?> =
    mapOf("id" to folder.id, "name" to folder.name, "parentId" to folder.parentId)

/** The folder that cloud document [id] holds, or null when there is none or its name is no number. */
internal fun folderFromCloud(id: String, data: Map<String, Any?>?): BookmarkFolder? {
    if (data == null) return null
    return BookmarkFolder(
        id = id.toLongOrNull() ?: return null,
        name = data["name"].toString(),
        parentId = data["parentId"].asLong(),
        synced = true
    )
}

private fun Any?.asLong(): Long? = when (this) {
    is Number -> toLong()
    is String -> toLongOrNull()
    else -> null
}

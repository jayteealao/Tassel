package xyz.graphitenerd.tassel.service

import android.util.Log
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentChange.Type.REMOVED
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

@Singleton
open class StorageServiceImpl @Inject constructor(
    val firestore: FirebaseFirestore,
    val scope: CoroutineScope
) : StorageService {
    private var listenerRegistration: ListenerRegistration? = null

    private var userId: String? = null

    override fun setUserId(userId: String) {
        this@StorageServiceImpl.userId = userId
        setBookmarksRef(userId)
        setFoldersRef(userId)
    }

    private var bookmarksRef: CollectionReference? = null
    private fun setBookmarksRef(userId: String) {
        bookmarksRef = firestore
            .collection(APPDATA_COLLECTION)
            .document(userId)
            .collection("Bookmarks")
    }

    private lateinit var foldersRef: CollectionReference
    private fun setFoldersRef(userId: String) {
        foldersRef = firestore
            .collection(APPDATA_COLLECTION)
            .document(userId)
            .collection("Folders")
    }
    override fun isUserSet() = userId != null

    override fun addListener(
        userId: String,
        onDocumentEvent: (Boolean, Bookmark) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val query = firestore.collection(
            APPDATA_COLLECTION
        ).document(userId).collection("Bookmarks").orderBy("creationDate")

        listenerRegistration = query.addSnapshotListener { value, error ->
            if (error != null) {
                onError(error)
                return@addSnapshotListener
            }

            value?.documentChanges?.forEach {
                val wasDocumentDeleted = it.type == REMOVED
//                val task = it.document
                it.document.toObject<Bookmark>()
                val bookmark = it.document.toObject<Bookmark>()
                onDocumentEvent(wasDocumentDeleted, bookmark)
            }
        }
    }

    override fun removeListener() {
        listenerRegistration?.remove()
    }

    override suspend fun syncBookmarksToFirebase(
        getLocalBookmark: suspend (Long) -> List<Bookmark>,
        onError: (Throwable) -> Unit
    ) {
        var bookmark: Bookmark?
        bookmarksRef?.orderBy(
            "creationDate",
            Query.Direction.DESCENDING
        )?.limit(1)?.get(Source.SERVER)?.addOnSuccessListener { querySnapshot ->
            bookmark = querySnapshot.toBookmarks().firstOrNull()
            scope.launch {
                getLocalBookmark(bookmark?.creationDate ?: 0).forEach {
                    bookmarksRef?.document(it.id.toString())?.set(it)
                }
            }
        }?.addOnFailureListener {
//            Log.d("sync", "error: ${it.message}")
        }
    }

    override fun syncBookmarksFromFirebase(
        onError: (Throwable) -> Unit,
        onResult: (List<Bookmark>) -> Unit
    ) {
        bookmarksRef?.count()?.get(AggregateSource.SERVER)?.addOnSuccessListener {
            val count = it.count.toInt()
            Log.d("sync storage service", "count: $count")
        }
        bookmarksRef?.orderBy(
            "creationDate",
            Query.Direction.DESCENDING
        )?.get(Source.SERVER)?.addOnSuccessListener { querySnapshot ->
            val bookmarks = querySnapshot.toBookmarks()
            onResult(bookmarks)
        }?.addOnFailureListener {
        }
    }

    override fun syncFoldersFromFirebase(
        onError: (Throwable) -> Unit,
        onResult: (List<BookmarkFolder>) -> Unit
    ) {
        foldersRef.orderBy("parentId", Query.Direction.ASCENDING).get(Source.SERVER)
            .addOnSuccessListener { querySnapshot ->
                val folders = querySnapshot.toFolders()
                onResult(folders)
            }
    }

    override suspend fun syncFoldersToCloud(folders: List<BookmarkFolder>) {
//        Log.d("","folder sync started")
        folders.forEach {
            scope.launch {
                foldersRef.document(it.id.toString()).set(it).addOnSuccessListener {
//                    Log.d("","folder synced")
                }
            }
        }
    }

    override suspend fun saveBookmark(bookmark: Bookmark, onSuccess: (Bookmark) -> Unit) {
        scope.launch {
            bookmarksRef?.document(bookmark.id.toString())?.set(bookmark)?.addOnSuccessListener {
                onSuccess(bookmark.copy(synced = true))
            }
        }
    }

    override suspend fun saveFolder(folder: BookmarkFolder) {
        scope.launch {
            foldersRef.document(folder.id.toString()).set(folder)
        }
    }

    companion object {
        private const val APPDATA_COLLECTION = "UserData"
    }
}

fun QuerySnapshot.toBookmarks(): List<Bookmark> =
    documents.mapNotNull { bookmarkFromCloud(it.id, it.data) }

/**
 * The bookmark that cloud document [id] with fields [data] holds, or null when it has no link.
 * An absent or blank text field stays null (never the text "null"), an absent folder is Home, and
 * an absent creation date is now.
 */
internal fun bookmarkFromCloud(id: String, data: Map<String, Any?>?): Bookmark? {
    fun text(key: String) = (data?.get(key) as? String)?.takeIf { it.isNotBlank() }
    fun number(key: String) = when (val value = data?.get(key)) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }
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
        creationDate = number("creationDate") ?: System.currentTimeMillis()
    )
}

fun QuerySnapshot.toFolders(): List<BookmarkFolder> = this.documents.map {
    val data = it.data
    BookmarkFolder(
        id = it.id.toLong(),
        name = data?.get("name").toString(),
        parentId = if (data?.get("parentId") ==
            null
        ) {
            null
        } else {
            data.get("parentId").toString().toLong()
        }
    )
}

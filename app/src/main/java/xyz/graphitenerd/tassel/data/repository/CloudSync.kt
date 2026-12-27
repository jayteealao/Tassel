package xyz.graphitenerd.tassel.data.repository

import android.util.Log
import androidx.room3.withWriteTransaction
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.StorageService

/**
 * Keeps the phone and the cloud copy of the signed-in person the same. What still has to be sent is
 * marked in the database, so nothing is lost when the app is closed or the connection drops: the
 * next [send] takes it along. It runs in the app's scope, one download or sending at a time.
 */
@Singleton
class CloudSync @Inject constructor(
    private val db: AppDatabase,
    private val storage: StorageService,
    private val accounts: AccountService,
    private val scope: CoroutineScope
) {
    private val bookmarks = db.bookmarkDao()
    private val folders = db.folderDao()

    private val oneAtATime = Mutex()

    /** Whether a [send] waits for its turn; it will send what a later one would. */
    private val sendWaits = AtomicBoolean()

    /** Sends what waits at each of [connections]. */
    fun start(connections: Flow<Unit>) {
        scope.launch { connections.collect { send() } }
    }

    /** Sends everything that waits, in the background; nothing happens while signed out. */
    fun send() {
        if (sendWaits.getAndSet(true)) return
        scope.launch {
            oneAtATime.withLock {
                sendWaits.set(false)
                if (accounts.hasUser() && sendFolders()) sendBookmarks()
            }
        }
    }

    /**
     * Runs [signIn], brings in what that account has in the cloud, then sends what waits. Nothing is
     * sent in between, as the folders and links of the cloud have to be known first. Returns false
     * when the cloud could not be read: the person is signed out again then, so that a next sign-in
     * does it. It goes on when the caller is gone.
     */
    suspend fun download(signIn: suspend () -> Unit): Boolean = scope.async {
        val done = oneAtATime.withLock {
            signIn()
            try {
                // Folders first: a bookmark refers to its folder.
                storeFolders(storage.loadFolders())
                storeBookmarks(storage.loadBookmarks())
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "The cloud copy was not loaded: ${kindOf(e)}")
                accounts.signOut()
                false
            }
        }
        if (done) send()
        done
    }.await()

    // From the cloud

    private suspend fun storeFolders(cloud: List<BookmarkFolder>) = db.withWriteTransaction {
        val inCloud = cloud.associateBy { it.id }
        // Parents first, as the new number of a parent decides whether a subfolder is the same.
        val checked = mutableSetOf(HOME_FOLDER_ID)
        var here = folders.getFolders()
        while (true) {
            val folder = here.firstOrNull {
                it.id !in checked && (it.parentId == null || it.parentId in checked)
            } ?: break
            val other = inCloud[folder.id]?.takeUnless { sameFolder(folder, it) }
            if (other == null) {
                checked += folder.id
            } else {
                checked += folders.renumber(folder.id)
                here = folders.getFolders()
            }
        }
        (mergeFolders(here, cloud) - here.toSet()).forEach { folders.insertFolder(it) }
    }

    private suspend fun storeBookmarks(cloud: List<Bookmark>) {
        val byId = cloud.associateBy { it.id }
        // The newest last, so that of a link with two documents the newest change stays.
        cloud.sortedBy { it.lastChange() }.chunked(BATCH).forEach { storeBatch(it, byId) }
        // Marked as sent, but not in this cloud: sent to another account, or never sent.
        db.withWriteTransaction {
            bookmarks.getSentBookmarkIds().filterNot { it in byId }.chunked(BATCH)
                .forEach { bookmarks.markWaiting(it) }
        }
    }

    /** One batch in one transaction, which also reads the rows that it may replace. */
    private suspend fun storeBatch(batch: List<Bookmark>, cloud: Map<Long, Bookmark>) =
        db.withWriteTransaction {
            val folderIds = folders.getFolders().mapTo(HashSet()) { it.id }

            // A bookmark whose folder is not here shows in Home, and its cloud copy stays as it is.
            fun Bookmark.placed() =
                if (folderId in folderIds) this else copy(folderId = HOME_FOLDER_ID)

            val links = batch.map { it.rawUrl }
            val before = bookmarks.getMatchingBookmarks(batch.map { it.id }, links)
            val byLink = before.associateByTo(HashMap()) { it.rawUrl }
            val byId = before.associateByTo(HashMap()) { it.id }
            for (document in batch) {
                var merged = document.placed()
                byId.remove(document.id)?.let { row ->
                    byLink.remove(row.rawUrl)
                    merged = newest(row, merged)
                }
                // The same link under another id: one stays, under an id that the cloud has.
                byLink.remove(merged.rawUrl)?.let { row ->
                    byId.remove(row.id)
                    val either = newest(row, merged)
                    merged = if (row.id in cloud) either else either.copy(id = document.id)
                }
                val sent = cloud.getValue(merged.id).placed()
                merged = merged.copy(
                    synced = merged.sameChange(sent),
                    openWaits = !merged.sameOpens(sent)
                )
                byLink[merged.rawUrl] = merged
                byId[merged.id] = merged
            }
            bookmarks.deleteBookmark(before.filter { it.rawUrl !in byLink })
            bookmarks.addBookmarks(byLink.values - before.toSet())
        }

    // To the cloud

    /** Sends the folders, a parent before its subfolders; false when there is no connection. */
    private suspend fun sendFolders(): Boolean {
        val refused = mutableSetOf<Long>()
        while (true) {
            val folder =
                folders.getWaitingFolders().firstOrNull { it.id !in refused } ?: return true
            when (attempt("folder") { sendFolder(folder) }) {
                Outcome.Sent -> Unit
                Outcome.Refused -> refused += folder.id
                Outcome.NoConnection -> return false
            }
        }
    }

    private suspend fun sendFolder(folder: BookmarkFolder) {
        var clash = false
        storage.updateFolder(folder.id) { cloud ->
            clash = cloud != null && !sameFolder(folder, cloud)
            val there = cloud != null && cloud.parentId == folder.parentId
            folder.takeUnless { clash || there }
        }
        if (clash) folders.renumber(folder.id) else folders.markSent(folder.id, folder.parentId)
    }

    private suspend fun sendBookmarks() {
        bookmarks.getWaitingBookmarks().chunked(AT_ONCE).forEach { some ->
            val outcomes = coroutineScope {
                some.map { async { attempt("bookmark") { sendBookmark(it) } } }.awaitAll()
            }
            if (Outcome.NoConnection in outcomes) return
        }
    }

    private suspend fun sendBookmark(bookmark: Bookmark) {
        var merged = bookmark
        storage.updateBookmark(bookmark.id) { cloud ->
            merged = if (cloud == null) bookmark else newest(bookmark, cloud)
            merged.takeUnless { cloud != null && it.sameChange(cloud) && it.sameOpens(cloud) }
        }
        db.withWriteTransaction {
            // Changed or deleted while it was on its way: what the phone has now stays, and waits.
            if (bookmarks.getBookmarkByUrl(bookmark.rawUrl) == bookmark) storeSent(bookmark, merged)
        }
    }

    /** Puts [merged], which the cloud has now, in the place of [bookmark]. */
    private suspend fun storeSent(bookmark: Bookmark, merged: Bookmark) {
        val known = folders.getFolders().any { it.id == merged.folderId } || merged.folderId == null
        val row = merged.copy(
            folderId = if (known) merged.folderId else HOME_FOLDER_ID,
            synced = true,
            openWaits = false
        )
        if (row.rawUrl != bookmark.rawUrl) {
            bookmarks.deleteBookmark(listOf(bookmark))
            // The newer link can be stored already, as another bookmark with a newer change.
            val other = bookmarks.getBookmarkByUrl(row.rawUrl)
            if (other != null && other.lastChange() > row.lastChange()) return
        }
        bookmarks.addBookmark(row)
    }

    private enum class Outcome { Sent, Refused, NoConnection }

    /** Runs [send]. A failure is logged by its kind only, as its message can hold private text. */
    private suspend fun attempt(what: String, send: suspend () -> Unit): Outcome = try {
        send()
        Outcome.Sent
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(SYNC_TAG, "A $what did not reach the cloud: ${kindOf(e)}")
        when ((e as? FirebaseFirestoreException)?.code) {
            Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED -> Outcome.NoConnection
            else -> Outcome.Refused
        }
    }

    private fun kindOf(e: Exception): String =
        (e as? FirebaseFirestoreException)?.code?.name ?: e.javaClass.simpleName

    private companion object {
        /** The log tag of the cloud sync. */
        const val SYNC_TAG = "TasselSync"

        /** The bookmarks of one transaction of a download. */
        const val BATCH = 250

        /** The bookmarks that are sent side by side. */
        const val AT_ONCE = 8
    }
}

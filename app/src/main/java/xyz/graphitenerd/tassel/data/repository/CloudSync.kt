package xyz.graphitenerd.tassel.data.repository

import android.util.Log
import androidx.room3.withWriteTransaction
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.PhoneContent
import xyz.graphitenerd.tassel.data.WaitingDelete
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.CloudDelete
import xyz.graphitenerd.tassel.service.PictureCache
import xyz.graphitenerd.tassel.service.StorageService
import xyz.graphitenerd.tassel.service.UploadEnd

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
    private val deletions: Deletions,
    private val pictures: PictureCache,
    private val scope: CoroutineScope
) {
    private val bookmarks = db.bookmarkDao()
    private val folders = db.folderDao()
    private val waitingDeletes = db.waitingDeleteDao()
    private val content = db.phoneContentDao()

    private val oneAtATime = Mutex()

    /** How long a sign-out sends before it asks what to do with the rest. */
    internal var sendLimit = 20_000L

    /** How long after a delete was sent a cut-off upload can still arrive; see [sendDelete]. */
    internal var confirmAfter = 60_000L

    /** The folders that got a new number since the app started, with the number before. */
    private val renumbered = ConcurrentHashMap<Long, Long>()

    /**
     * The folders that this phone sent a change of a bookmark into and that [confirmFolders] has not
     * found in the cloud since. A sending that breaks off leaves them for the next one.
     */
    private val filedIn: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    private val _emptied = MutableStateFlow(0)

    /** How often the phone was emptied since the app started, for a sign-out or another account. */
    val emptied: StateFlow<Int> = _emptied.asStateFlow()

    /** Whether a [send] waits for its turn; it will send what a later one would. */
    private val sendWaits = AtomicBoolean()

    /** The sending that has its turn or had the last one; a sign-out ends it and sends by itself. */
    @Volatile
    private var sending: Job? = null

    /** Whether a sign-out runs or waits for its turn: nothing else is sent then. */
    @Volatile
    private var signingOut = false

    /**
     * Ends a session whose sign-in or sign-out was cut off when the app was closed; otherwise notes
     * whose bookmarks these are, as an update can find a session that an earlier version began. Then
     * sends what waits at each of [connections].
     */
    fun start(connections: Flow<Unit>) {
        scope.launch {
            oneAtATime.withLock {
                val found = content.find() ?: PhoneContent()
                when {
                    found.sessionUnfinished -> {
                        // The app can have been closed after the phone was emptied, before this.
                        if (found.account == null) pictures.clear()
                        endSession()
                    }

                    accounts.hasUser() && found.account != accounts.getUserId() ->
                        content.put(PhoneContent(accounts.getUserId()))
                }
            }
            connections.collect { send() }
        }
    }

    /** Sends everything that waits, in the background; nothing happens while signed out. */
    fun send() {
        if (sendWaits.getAndSet(true)) return
        scope.launch {
            oneAtATime.withLock {
                sendWaits.set(false)
                sending = currentCoroutineContext().job
                if (!signingOut && accounts.hasUser()) sendTo(accounts.getUserId())
            }
        }
    }

    /**
     * Runs [signIn], brings in what that account has in the cloud, then sends what waits. Nothing is
     * sent in between, as the folders and links of the cloud have to be known first. What the phone
     * holds of another account goes, after [mayLose] said yes to what that account does not have.
     * Returns false when it said no or when the cloud could not be read: the person is signed out
     * again then, with everything in place. It goes on when the caller is gone.
     */
    suspend fun download(
        mayLose: suspend (Unsent) -> Boolean,
        signIn: suspend () -> Unit
    ): Boolean = scope.async {
        val done = oneAtATime.withLock {
            content.put(PhoneContent(content.find()?.account, sessionUnfinished = true))
            try {
                signIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!accounts.hasUser()) endSession()
                throw e
            }
            try {
                val account = accounts.getUserId()
                load(account, mayLose).also {
                    if (it) content.put(PhoneContent(account)) else endSession()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "The cloud copy was not loaded: ${kindOf(e)}")
                endSession()
                false
            }
        }
        if (done) send()
        done
    }.await()

    /**
     * Sends what waits, for [sendLimit] at most, then empties the phone and ends the session. Before
     * anything goes that is not in the cloud, [mayLose] is asked; when it says no, everything stays,
     * the session too, and this returns false. It goes on when the caller is gone.
     */
    suspend fun signOut(mayLose: suspend (Unsent) -> Boolean): Boolean = scope.async {
        signingOut = true
        sending?.cancel()
        val done = try {
            oneAtATime.withLock {
                val account = accounts.getUserId()
                deletions.closeAll()
                if (accounts.hasUser()) withTimeoutOrNull(sendLimit) { sendAll(account) }
                emptyPhone(Unsent(), mayLose) { deletions.toSend(account).any { it.sentAt == null } }
                    .also { if (it) endSession() }
            }
        } finally {
            signingOut = false
        }
        if (!done) send()
        done
    }.await()

    /** Ends the session, and notes that the next start has nothing left to end or to clear. */
    private suspend fun endSession() {
        accounts.signOut()
        filedIn.clear()
        content.put(PhoneContent(content.find()?.account))
    }

    /** What only this phone has, with [deletes] for the deletes. */
    private suspend fun unsent(deletes: Boolean = false) = Unsent(
        bookmarks.getUnsentIds().toSet(),
        folders.getUnsentIds().toSet(),
        deletes,
        bookmarks.getUnprovenIds().toSet(),
        folders.getUnprovenIds().toSet()
    )

    /**
     * Takes all bookmarks, their pictures and the folders but Home off the phone; the deletes that
     * wait stay. When more would be lost than [accepted], [mayLose] is asked first, and a no leaves
     * everything.
     */
    private suspend fun emptyPhone(
        accepted: Unsent,
        mayLose: suspend (Unsent) -> Boolean,
        deletesWait: suspend () -> Boolean = { false }
    ): Boolean {
        var mayGo = accepted
        while (true) {
            // Looked up in the step that empties, so nothing saved in between is lost unasked.
            val more = db.withWriteTransaction {
                val unsent = unsent(deletesWait())
                if (unsent in mayGo) {
                    bookmarks.removeAll()
                    folders.removeAll()
                    content.put(PhoneContent(account = null, sessionUnfinished = true))
                    // Also for a delete that was made meanwhile: its Undo would bring it back.
                    deletions.closeAll()
                    null
                } else {
                    unsent
                }
            }
            if (more == null) {
                _emptied.update { it + 1 }
                filedIn.clear()
                pictures.clear()
                return true
            }
            if (!mayLose(more)) return false
            mayGo = more
        }
    }

    // From the cloud

    /** Brings in the cloud copy of [account]; false when [mayLose] said no. */
    private suspend fun load(account: String, mayLose: suspend (Unsent) -> Boolean): Boolean {
        val owner = content.find()?.account
        val ofOthers = owner != null && owner != account
        val left = if (ofOthers) unsent() else Unsent()
        if (left !in Unsent() && !mayLose(left)) return false
        // All of it before anything is stored, as what is missing decides what goes here.
        val cloudFolders = storage.loadFolders()
        val cloudBookmarks = storage.loadBookmarks()
        if (ofOthers && !emptyPhone(left, mayLose)) return false
        // Before the first row: a download that breaks off in between leaves rows of this account.
        content.put(PhoneContent(account, sessionUnfinished = true))
        store(account, cloudFolders, cloudBookmarks)
        return true
    }

    /**
     * Stores what the cloud of [account] has. With [keepUnclear], a bookmark of which nobody knows
     * whether the phone or the cloud has the newer content stays as it is on both sides.
     */
    private suspend fun store(
        account: String,
        cloudFolders: List<BookmarkFolder>,
        cloudBookmarks: List<Bookmark>,
        keepUnclear: Boolean = false
    ) {
        deletions.cloudLoads()
        // What this cloud had, has not changed here, and is missing now was deleted on another
        // phone. A cloud without any bookmark says nothing of the kind: then nothing goes.
        val mayGo = cloudBookmarks.isNotEmpty()
        val inCloud = cloudFolders.mapTo(HashSet()) { it.id }
        val deletedThere: (BookmarkFolder) -> Boolean =
            { mayGo && it.id !in inCloud && it.unchangedSince(account) }
        // Folders first: a bookmark refers to its folder.
        storeFolders(cloudFolders, account, keepUnclear, deletedThere)
        storeBookmarks(cloudBookmarks, account, mayGo, keepUnclear)
        dropFolders(deletedThere)
        // Again, for a delete made during the download.
        deletions.cloudLoads()
    }

    private suspend fun storeFolders(
        loaded: List<BookmarkFolder>,
        account: String,
        keepUnclear: Boolean,
        deletedThere: (BookmarkFolder) -> Boolean
    ) = db.withWriteTransaction {
        val deletes = waitingDeletes.getWaiting(account)
        val cloud = loaded.filterNot { folder -> deletes.any { it.beats(folder) } }
            .map { it.copy(cloudOf = account) }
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
                checked += renumber(folder.id, keepUnclear)
                here = folders.getFolders()
            }
        }
        val merged = mergeFolders(here, cloud, deletedThere)
        (merged - here.toSet()).forEach { folders.insertFolder(it) }
    }

    /** Drops the folders that were deleted on another phone, unless something stays in them. */
    private suspend fun dropFolders(deletedThere: (BookmarkFolder) -> Boolean) =
        db.withWriteTransaction {
            var left = folders.getFolders().filter(deletedThere)
            while (left.isNotEmpty()) {
                val empty = folders.getEmptyFolderIds().toSet()
                val (gone, stay) = left.partition { it.id in empty }
                gone.forEach { folders.deleteFolder(it) }
                left = stay
                if (gone.isEmpty()) break
            }
            folders.markWaiting(left.map { it.id })
        }

    private suspend fun renumber(old: Long, keepUnproven: Boolean): Long =
        folders.renumber(old, keepUnproven).also { renumbered[it] = old }

    private suspend fun storeBookmarks(
        cloud: List<Bookmark>,
        account: String,
        mayGo: Boolean,
        keepUnclear: Boolean
    ) {
        val byId = cloud.associateBy { it.id }
        // The newest last, so that of a link with two documents the newest change stays.
        cloud.sortedBy { it.lastChange() }.chunked(BATCH)
            .forEach { storeBatch(it, byId, account, keepUnclear) }
        db.withWriteTransaction {
            if (mayGo) {
                bookmarks.getUnchangedSince(account).filterNot { it in byId }.chunked(BATCH)
                    .forEach { bookmarks.deleteBookmarksById(it) }
            }
            // Marked as sent, but not in this cloud: sent to another account, or never sent.
            bookmarks.getSentBookmarkIds().filterNot { it in byId }.chunked(BATCH)
                .forEach { bookmarks.markWaiting(it) }
        }
    }

    /** One batch in one transaction, which also reads the rows that it may replace. */
    private suspend fun storeBatch(
        batch: List<Bookmark>,
        cloud: Map<Long, Bookmark>,
        account: String,
        keepUnclear: Boolean
    ) = db.withWriteTransaction {
        val deletes = waitingDeletes.getWaiting(account)
        val folderIds = folders.getFolders().mapTo(HashSet()) { it.id }

        // A bookmark whose folder is not here shows in Home, and its cloud copy stays as it is.
        fun Bookmark.placed() =
            if (folderId in folderIds) this else copy(folderId = HOME_FOLDER_ID)

        val links = batch.map { it.rawUrl }
        val before = bookmarks.getMatchingBookmarks(batch.map { it.id }, links)
        val byLink = before.associateByTo(HashMap()) { it.rawUrl }
        val byId = before.associateByTo(HashMap()) { it.id }
        for (document in batch) {
            // Deleted here: it does not come back.
            if (document.id !in byId && deletes.any { it.beats(document) }) continue
            var merged = document.placed()
            val rows = listOfNotNull(byId[document.id], byLink[document.rawUrl])
            if (keepUnclear && rows.any { merge(it, merged) == null }) continue
            byId.remove(document.id)?.let { row ->
                byLink.remove(row.rawUrl)
                merged = merge(row, merged) ?: newest(row, merged)
            }
            // The same link under another id: one stays, under an id that the cloud has.
            byLink.remove(merged.rawUrl)?.let { row ->
                byId.remove(row.id)
                val either = merge(row, merged) ?: newest(row, merged)
                merged = if (row.id in cloud) either else either.copy(id = document.id)
            }
            val sent = cloud.getValue(merged.id).placed()
            merged = merged.copy(
                synced = merged.sameChange(sent),
                openWaits = !merged.sameOpens(sent),
                cloudOf = account,
                linkDownloaded = merged.linkDownloaded || merged.rawUrl == document.rawUrl
            )
            byLink[merged.rawUrl] = merged
            byId[merged.id] = merged
        }
        bookmarks.deleteBookmarks(before.map { it.rawUrl }.filter { it !in byLink })
        bookmarks.addBookmarks(byLink.values - before.toSet())
    }

    /**
     * What stays of a bookmark that the phone has as [phone] and the cloud as [cloud], or null when
     * nobody knows which of the two is newer. A folder that only got a new number is no difference:
     * the bookmark goes along with it.
     */
    private fun merge(phone: Bookmark, cloud: Bookmark): Bookmark? {
        val before = phone.folderId?.let { renumbered[it] } ?: phone.folderId
        if (phone.copy(folderId = before).unclearAgainst(cloud)) return null
        val merged = newest(phone, cloud)
        val goesAlong = phone.unclearAgainst(cloud)
        return if (goesAlong) merged.copy(folderId = phone.folderId) else merged
    }

    // To the cloud

    /** Sends what waits, and what an earlier version marked as sent but the cloud may not have. */
    private suspend fun sendAll(account: String) {
        if (bookmarks.getUnprovenIds().isNotEmpty()) {
            attempt("check of older bookmarks") {
                store(account, storage.loadFolders(), storage.loadBookmarks(), keepUnclear = true)
            }
        }
        sendTo(account)
    }

    /** Deletes come after the rest, so what was in a deleted folder has its new place by then. */
    private suspend fun sendTo(account: String) {
        // From an earlier sending: another phone can have deleted these on purpose since.
        val kept = filedIn.toSet()
        if (sendFolders(account) && sendBookmarks(account) &&
            confirmFolders(account, kept) && sendDeletes(account)
        ) {
            // A delete that was not carried out can bring a bookmark back, with a save of this phone.
            sendBookmarks(account)
        }
    }

    /**
     * Another phone can have deleted a folder that this one just sent a bookmark into. The bookmark
     * would point to a folder that is gone, or to another one that got its number since. So the
     * folder comes back, as it does at a sign-in when something is in it, and has a new number when
     * its own is taken; what is in it is then sent once more. One that is empty by now stays gone. One
     * of [kept], whose check waited, comes back only when the cloud still has a bookmark in it.
     */
    private suspend fun confirmFolders(account: String, kept: Set<Long>): Boolean {
        var renumbered = false
        val empty = folders.getEmptyFolderIds().toSet()
        val folders = folders.getFolders()
            .filter { it.id in filedIn && it.id !in empty && it.cloudOf == account }
        for (folder in folders) {
            val outcome = attempt("folder") {
                val clash = confirmFolder(folder, account, folder.id in kept)
                if (clash) renumber(folder.id, keepUnproven = true)
                renumbered = renumbered || clash
            }
            when (outcome) {
                Outcome.Sent -> filedIn -= folder.id
                Outcome.Refused -> Unit
                Outcome.NoConnection -> return false
            }
        }
        return !renumbered || (sendFolders(account) && sendBookmarks(account))
    }

    /** Brings [folder] back when the cloud lost it. Returns whether it needs a new number for that. */
    private suspend fun confirmFolder(
        folder: BookmarkFolder,
        account: String,
        kept: Boolean
    ): Boolean {
        var gone = false
        var clash = false
        suspend fun look(bringBack: Boolean) = storage.updateFolder(folder.id) { cloud ->
            gone = cloud == null
            clash = cloud != null && !sameFolder(folder, cloud.copy(cloudOf = account))
            folder.takeIf { gone && bringBack }
        }
        look(bringBack = !kept)
        if (kept && gone && storage.hasBookmarkIn(folder.id)) look(bringBack = true)
        return clash && (!kept || holdsOneOfOurs(folder.id))
    }

    /**
     * Whether a bookmark that this phone has in the folder [id] is there in the cloud too. The other
     * folder with that number has bookmarks of its own, so ours are asked for, up to the first.
     */
    private suspend fun holdsOneOfOurs(id: Long): Boolean =
        bookmarks.getBookmarksByFolderId(id).any { row ->
            var there = false
            storage.updateBookmark(row.id) { cloud ->
                there = cloud?.folderId == id
                null
            }
            there
        }

    /** Sends the folders, a parent before its subfolders; false when there is no connection. */
    private suspend fun sendFolders(account: String): Boolean {
        val refused = mutableSetOf<Long>()
        while (true) {
            val folder = notHeld({ folders.getWaitingFolders() }) { it.id !in this.folders }
                .firstOrNull { it.id !in refused } ?: return true
            when (attempt("folder") { sendFolder(folder, account) }) {
                Outcome.Sent -> Unit
                Outcome.Refused -> refused += folder.id
                Outcome.NoConnection -> return false
            }
        }
    }

    private suspend fun sendFolder(folder: BookmarkFolder, account: String) {
        var clash = false
        storage.updateFolder(folder.id) { cloud ->
            clash = cloud != null && !sameFolder(folder, cloud.copy(cloudOf = account))
            val there = cloud != null && cloud.parentId == folder.parentId
            folder.takeUnless { clash || there }
        }
        if (clash) {
            renumber(folder.id, keepUnproven = true)
        } else {
            folders.markSent(folder.id, folder.parentId, account)
        }
    }

    private suspend fun sendBookmarks(account: String): Boolean = sendEach(
        "bookmark",
        notHeld({ bookmarks.getWaitingBookmarks() }) { it.id !in this.bookmarks }
    ) { sendBookmark(it, account) }

    /**
     * What [read] finds, without what an open Undo can still put back. That is asked before and after
     * the read, as a delete or an Undo can come in between.
     */
    private suspend fun <T> notHeld(
        read: suspend () -> List<T>,
        mayGo: HeldMoves.(T) -> Boolean
    ): List<T> {
        val before = deletions.held()
        val found = read()
        val after = deletions.held()
        return found.filter { before.mayGo(it) && after.mayGo(it) }
    }

    private suspend fun sendDeletes(account: String): Boolean =
        sendEach("delete", deletions.toSend(account).filter(::isDue)) {
            val isFolder = it.kind == WaitingDelete.FOLDER
            val certain = if (isFolder) sendFolderDelete(it) else sendDelete(it, account)
            if (certain) {
                waitingDeletes.remove(it)
            } else {
                waitingDeletes.markSent(it.kind, it.id, System.currentTimeMillis())
            }
        }

    /** Sends [items], some side by side; false when there is no connection. */
    private suspend fun <T> sendEach(
        what: String,
        items: List<T>,
        send: suspend (T) -> Unit
    ): Boolean = items.chunked(AT_ONCE).all { some ->
        val outcomes = coroutineScope {
            some.map { async { attempt(what) { send(it) } } }.awaitAll()
        }
        Outcome.NoConnection !in outcomes
    }

    /** Whether [delete] has not been sent, or so long ago that it can be confirmed. */
    private fun isDue(delete: WaitingDelete): Boolean {
        val sentAt = delete.sentAt ?: return true
        // A clock that was set back does not hold it for long.
        return abs(System.currentTimeMillis() - sentAt) >= confirmAfter
    }

    /**
     * Sends [delete]. A bookmark that is here again is no longer deleted: it stays in the cloud too.
     * Returns whether that settles it. It does not when an upload that was cut off, now or before the
     * app was closed, can still arrive after the delete: then a later sending confirms it.
     */
    private suspend fun sendDelete(delete: WaitingDelete, account: String): Boolean {
        val ids = delete.rawUrl?.let { storage.findBookmarks(it) }.orEmpty() + delete.id
        val here = bookmarks.getBookmarksById(ids).map { it.id }
        val ends = (ids.toSet() - here.toSet()).associateWith { id ->
            storage.deleteBookmark(id) { delete.beats(it) }
        }
        val changedSince = ends.values.mapNotNull { it.kept }
        if (changedSince.isNotEmpty()) {
            val changed = changedSince.associateBy { it.id }
            storeBatch(changedSince, changed, account, keepUnclear = true)
        }
        // An upload of this phone goes to its own id. Nothing there can mean that it is on its way.
        val own = ends[delete.id] ?: return true
        return settles(delete, own, certain = own.found && own.upload == UploadEnd.Known)
    }

    /**
     * The same for a folder. That there was none in the cloud does not make it wait: a folder has no
     * time of a change, so a late second delete could take one that another phone needed again.
     */
    private suspend fun sendFolderDelete(delete: WaitingDelete): Boolean {
        if (folders.getFolders().any { it.id == delete.id }) return true
        val own = storage.deleteFolder(delete.id) { delete.beats(it) }
        return settles(delete, own, certain = own.upload == UploadEnd.Known)
    }

    private fun settles(delete: WaitingDelete, own: CloudDelete<*>, certain: Boolean): Boolean =
        own.kept != null || certain ||
            (delete.sentAt != null && own.upload != UploadEnd.Running)

    private suspend fun sendBookmark(bookmark: Bookmark, account: String) {
        val caller = currentCoroutineContext().job
        var merged = bookmark
        // Set when only the opens are sent: nobody knows which content is newer, so each side keeps
        // its own. The row stays without a mark of the cloud, so a sign-out names it.
        var unclear = false
        storage.updateBookmark(bookmark.id) { cloud ->
            val either = if (cloud == null) bookmark else merge(bookmark, cloud)
            unclear = either == null
            merged = either
                ?: cloud?.withOpensOf(bookmark)?.withSavesOf(bookmark, cloud)
                ?: bookmark
            // Deleted on another phone and only opened here, or filled in by its page: that does not
            // bring it back. It goes from this phone too when a whole download confirms that.
            val deletedThere = cloud == null && bookmark.cloudOf == account &&
                (bookmark.synced || bookmark.neverChanged())
            val same = cloud != null && merged.sameChange(cloud) && merged.sameOpens(cloud)
            val written = !deletedThere && !same
            val folder = merged.folderId
            val files = written && !bookmark.synced && folder == bookmark.folderId
            // Before it is written, as it can arrive without an answer. The cloud can still ask after
            // a sign-out cut this off: then there is nothing left to check.
            if (files && folder != null && caller.isActive) filedIn += folder
            merged.takeIf { written }
        }
        db.withWriteTransaction {
            // Changed or deleted while it was on its way: what the phone has now stays, and waits.
            val unchanged = bookmarks.getBookmarkByUrl(bookmark.rawUrl) == bookmark
            if (unchanged && unclear) {
                bookmarks.addBookmark(bookmark.withOpensOf(merged).copy(openWaits = false))
            } else if (unchanged) {
                val sameLink = merged.rawUrl == bookmark.rawUrl
                // The cloud had the bookmark of another phone there, and now this phone has it.
                val isOther = merged.creationDate != bookmark.creationDate
                storeSent(
                    bookmark,
                    merged.copy(
                        cloudOf = account,
                        linkDownloaded = (bookmark.linkDownloaded && sameLink) || isOther
                    )
                )
            } else if (merged.sameChange(bookmark)) {
                // An Undo took this change back, with its time, before the cloud was known to have it.
                val takenBack = bookmarks.getBookmarksById(listOf(bookmark.id))
                    .filter { it.lastChange() < merged.lastChange() }
                    .map { it.copy(changedAt = merged.lastChange() + 1, synced = false) }
                bookmarks.addBookmarks(takenBack)
            }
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
            bookmarks.deleteBookmarks(listOf(bookmark.rawUrl))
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

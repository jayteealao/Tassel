package xyz.graphitenerd.tassel.data.repository

import androidx.room3.withWriteTransaction
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.WaitingDelete
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.DeletedFolder
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.model.FIRST_RANDOM_FOLDER_ID
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.service.AccountService

/**
 * Deletes on the phone, and brings back. A delete stores in the same step what the cloud still has
 * to delete. While its Undo is open that is held back, in memory only: when the app is closed, the
 * Undo is gone and the delete is sent at the next start.
 */
@Singleton
class Deletions @Inject constructor(
    private val db: AppDatabase,
    private val accounts: AccountService
) {
    private val bookmarks = db.bookmarkDao()
    private val folders = db.folderDao()
    private val waiting = db.waitingDeleteDao()
    private val content = db.phoneContentDao()

    /**
     * The deletes whose Undo is open, and whether no cloud copy was loaded since. What moved up out of
     * their folders is not sent either, so the Undo has nothing to take back in the cloud.
     */
    private val undoOpen = ConcurrentHashMap<Deletion, Boolean>()

    private val _undosPassed = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** Emits when [closeAll] ended every open Undo. */
    val undosPassed: SharedFlow<Unit> = _undosPassed.asSharedFlow()

    /**
     * Deletes the bookmarks [bookmarkIds] and the folders [folderIds], all or nothing. What is in a
     * folder moves up to its parent. The Undo stays open until [close]. With [savedAt] it takes back
     * a save that was made then: a bookmark with another creation date that has the id now stays, and
     * so does every other document of the link in the cloud.
     */
    suspend fun delete(
        bookmarkIds: List<Long>,
        folderIds: List<Long>,
        savedAt: Long? = null
    ): Deletion {
        var deletion: Deletion? = null
        try {
            return db.withWriteTransaction {
                val now = System.currentTimeMillis()
                // Whose bookmarks they are, also when the session has ended since.
                val account = content.find()?.account ?: accounts.getUserId().ifEmpty { null }
                val marks = deleteBookmarks(bookmarkIds, account, now, savedAt)
                val gone = if (folderIds.isEmpty()) {
                    emptyList()
                } else {
                    val stored = folders.getFolders().map { it.id } - HOME_FOLDER_ID
                    folderIds.filter { it in stored }.map { deleteFolder(it, account, now) }
                }
                // Open before the delete can be seen, so that it is never sent too early.
                Deletion(marks, gone).also {
                    deletion = it
                    undoOpen[it] = true
                }
            }
        } catch (e: Throwable) {
            deletion?.let { undoOpen.remove(it) }
            throw e
        }
    }

    private suspend fun deleteBookmarks(
        ids: List<Long>,
        account: String?,
        now: Long,
        savedAt: Long?
    ): List<Bookmark> {
        if (ids.isEmpty()) return emptyList()
        val rows = bookmarks.getBookmarksById(ids)
            .filter { savedAt == null || it.creationDate == savedAt }
        val links = rows.map { it.rawUrl }
        waiting.addBookmarks(links, account, now, onlyTheseIds = savedAt != null)
        if (savedAt != null) {
            // A download put the first bookmark of the link in the place of this save. That one stays,
            // and what this phone sent of the save goes.
            (ids - rows.map { it.id }.toSet()).forEach { id ->
                waiting.add(
                    WaitingDelete(
                        kind = WaitingDelete.BOOKMARK,
                        id = id,
                        account = account,
                        rawUrl = null,
                        name = null,
                        creationDate = savedAt,
                        deletedAt = now
                    )
                )
            }
        }
        bookmarks.deleteBookmarks(links)
        return rows
    }

    private suspend fun deleteFolder(id: Long, account: String?, now: Long): DeletedFolder {
        val folder = folders.getFolderById(id)
        val content = bookmarks.getBookmarksByFolderId(id)
        val subfolders = folders.getFolderChildren(id)
        val parent = folder.parentId ?: HOME_FOLDER_ID
        bookmarks.moveBookmarks(content.map { it.id }, parent, now)
        folders.moveFolders(subfolders.map { it.id }, parent)
        val after = bookmarks.getBookmarksById(content.map { it.id }).associateBy { it.id }
        val moved = content.map { BookmarkChange(it, after.getValue(it.id)) }
        val deleted = DeletedFolder(folder, moved, subfolders)
        // Without an account, a number of the old kind says nothing about the cloud of the next one:
        // the folder that has it there is another phone's, also under the same name.
        val nobodys = account == null && folder.cloudOf == null && id < FIRST_RANDOM_FOLDER_ID
        if (!nobodys) {
            waiting.add(
                WaitingDelete(
                    kind = WaitingDelete.FOLDER,
                    id = id,
                    account = account,
                    rawUrl = null,
                    name = folder.name,
                    creationDate = null,
                    deletedAt = now
                )
            )
        }
        folders.deleteFolder(folder)
        return deleted
    }

    /**
     * Brings back all of [deletion] or, when it throws, nothing. A bookmark whose folder is gone
     * comes back in Home. A link that was saved again meanwhile keeps its newer bookmark. Once the
     * Undo has passed, this does nothing.
     */
    suspend fun undo(deletion: Deletion) {
        db.withWriteTransaction {
            // The cloud can have changed since: then what comes back is compared with it and sent.
            // A sign-out ends every Undo, and nothing may come back on the emptied phone.
            val asItWas = undoOpen[deletion] ?: return@withWriteTransaction
            val now = System.currentTimeMillis()
            val here = folders.getFolders().mapTo(HashSet()) { it.id }
            // The folder deleted last comes first: it can have been in one deleted before it.
            deletion.folders.asReversed().forEach {
                if (it.folder.id !in here) folders.insertNewFolder(it.folder.back(asItWas, here))
                here += it.folder.id
                // What moved up was held back until now; see [held].
                bookmarks.undoChanges(it.moved, neverSent = true, compare = !asItWas)
                it.subfolders.forEach { sub ->
                    folders.moveBack(sub.id, it.movedTo, it.folder.id, sub.synced)
                }
                waiting.remove(WaitingDelete.FOLDER, listOf(it.folder.id))
            }
            val marks = deletion.bookmarks
            if (marks.isNotEmpty()) undoBookmarks(marks, asItWas, here, now)
        }
        undoOpen.remove(deletion)
    }

    private suspend fun undoBookmarks(
        deleted: List<Bookmark>,
        asItWas: Boolean,
        folderIds: Set<Long>,
        now: Long
    ) {
        val again = bookmarks.getMatchingBookmarks(deleted.map { it.id }, deleted.map { it.rawUrl })
        val ids = again.mapTo(HashSet()) { it.id }
        val links = again.mapTo(HashSet()) { it.rawUrl }
        val back = deleted.filter { it.id !in ids && it.rawUrl !in links }
        waiting.remove(WaitingDelete.BOOKMARK, back.map { it.id })
        bookmarks.addBookmarks(
            back.map {
                // Compared with the cloud again, and no newer than it was.
                val row = if (asItWas) {
                    it
                } else {
                    it.copy(openWaits = true, cloudOf = null, linkDownloaded = false)
                }
                if (row.folderId == null || row.folderId in folderIds) {
                    row
                } else {
                    row.copy(
                        folderId = HOME_FOLDER_ID,
                        changedAt = maxOf(now, row.lastChange() + 1),
                        synced = false
                    )
                }
            }
        )
    }

    private fun BookmarkFolder.back(asItWas: Boolean, folderIds: Set<Long>): BookmarkFolder {
        val row = if (asItWas) this else copy(synced = false, cloudOf = null)
        val placed = row.parentId == null || row.parentId in folderIds
        return if (placed) row else row.copy(parentId = HOME_FOLDER_ID, synced = false)
    }

    /** The Undo of [deletion] has passed: the delete can be sent. */
    fun close(deletion: Deletion) {
        undoOpen.remove(deletion)
    }

    /** The Undo of every delete has passed. One that is being undone right now is undone first. */
    suspend fun closeAll() {
        db.withWriteTransaction { undoOpen.clear() }
        _undosPassed.tryEmit(Unit)
    }

    /** A cloud copy is loaded, so what an open Undo brings back can differ from it. */
    fun cloudLoads() = undoOpen.replaceAll { _, _ -> false }

    /** The bookmarks and the folders that moved because of a delete whose Undo is open. */
    fun held(): HeldMoves {
        val open = undoOpen.keys.flatMap { it.folders }
        return HeldMoves(
            open.flatMapTo(HashSet()) { folder -> folder.moved.map { it.before.id } },
            open.flatMapTo(HashSet()) { folder -> folder.subfolders.map { it.id } }
        )
    }

    /** The deletes to send to [account] now: those whose Undo has passed. */
    suspend fun toSend(account: String): List<WaitingDelete> {
        // Read before the open ones are looked up, as a delete opens its Undo before it is stored.
        val stored = waiting.getWaiting(account)
        val held = undoOpen.keys.flatMapTo(HashSet()) { open ->
            open.bookmarks.map { WaitingDelete.BOOKMARK to it.id } +
                open.folders.map { WaitingDelete.FOLDER to it.folder.id }
        }
        return stored.filterNot { (it.kind to it.id) in held }
    }
}

/** The ids of [bookmarks] and [folders] that are not sent yet. */
class HeldMoves(val bookmarks: Set<Long>, val folders: Set<Long>)

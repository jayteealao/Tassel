// The bookmark fixtures below keep their real URLs, titles and descriptions on one line each.
@file:Suppress("ktlint:standard:max-line-length")

package xyz.graphitenerd.tassel

import androidx.paging.PagingData
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.DeletedFolder
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.model.Unsent

/**
 * An in-memory stand-in for the bookmark and folder repositories, seeded with [seedBookmarks]
 * and [seedFolders] ([bookmarks] and [folders] by default). Like Room, every Flow it returns
 * emits again after each change.
 */
class FakeRepository(
    seedBookmarks: List<Bookmark> = bookmarks,
    seedFolders: List<BookmarkFolder> = folders,
    private val now: () -> Long = { System.currentTimeMillis() }
) : IBookmarkRepository,
    IFolderRepository {

    private val bookmarkState = MutableStateFlow(seedBookmarks.toList())
    private val folderState = MutableStateFlow(seedFolders.toList())

    private val storedBookmarks: List<Bookmark> get() = bookmarkState.value
    private val storedFolders: List<BookmarkFolder> get() = folderState.value

    /** When true, [moveBookmarks] throws and moves nothing, as a failed database write would. */
    var failMoves = false

    /** When true, the next [observeSearch] fails, as a failed database read would. */
    var failSearch = false

    /** When true, the next [observeFolderSummaries] fails, as a failed database read would. */
    var failFolderList = false

    /** How many searches [observeSearch] started. */
    var searchCount = 0
        private set

    private fun updateBookmarksByUrl(url: String, change: (Bookmark) -> Bookmark) {
        bookmarkState.update { list -> list.map { if (it.rawUrl == url) change(it) else it } }
    }

    fun getAllBookmarks(): Flow<List<Bookmark>> = bookmarkState

    override suspend fun getAllBookmarkIds(): List<Long> = storedBookmarks.map { it.id }

    override fun observeSearch(query: String, limit: Int): Flow<List<Bookmark>> = flow {
        searchCount++
        if (failSearch) error("search failed")
        val needle = query.trim()
        emitAll(
            bookmarkState.map { list ->
                list.filter { bookmark ->
                    listOf(bookmark.title, bookmark.url, bookmark.rawUrl, bookmark.desc)
                        .any { it.orEmpty().contains(needle, ignoreCase = true) }
                }.sortedByDescending { it.creationDate }.take(limit)
            }
        )
    }

    override suspend fun addBookmark(bookmark: Bookmark): Long {
        bookmarkState.update { list -> list.filterNot { it.rawUrl == bookmark.rawUrl } + bookmark }
        return bookmark.id
    }

    override suspend fun getBookmarkById(id: Long): Bookmark = storedBookmarks.first { it.id == id }

    private fun getBookmarkByUrl(rawUrl: String): Bookmark? =
        storedBookmarks.firstOrNull { it.rawUrl == rawUrl }

    override suspend fun getBookmarksById(ids: List<Long>): List<Bookmark> =
        storedBookmarks.filter { it.id in ids }

    override fun getBookmarksByFolders(id: Long): Flow<List<Bookmark>> =
        bookmarkState.map { list -> list.filter { it.folderId == id } }.distinctUntilChanged()

    /** Every bookmark sent to the cloud, in order. */
    val cloudSaves = mutableListOf<Bookmark>()

    override suspend fun saveBookmark(bookmark: Bookmark) {
        bookmarkState.update { list -> list.filterNot { it.id == bookmark.id } }
        addBookmark(bookmark.copy(synced = false))
    }

    override suspend fun saveIfFree(bookmark: Bookmark, isNew: Boolean): Bookmark? {
        val taken = getBookmarkByUrl(bookmark.rawUrl)
        if (taken != null && (isNew || taken.id != bookmark.id)) return taken
        saveBookmark(bookmark)
        return null
    }

    override suspend fun edit(
        id: Long,
        shown: Bookmark?,
        change: (Bookmark) -> Bookmark
    ): Bookmark? = saveIfFree(change(getBookmarkById(id)), isNew = false)

    override suspend fun saveAgain(rawUrl: String): Bookmark? = getBookmarkByUrl(rawUrl)

    override suspend fun fillIn(id: Long, fill: (Bookmark) -> Bookmark): BookmarkChange? {
        val row = storedBookmarks.firstOrNull { it.id == id } ?: return null
        return BookmarkChange(row, fill(row).copy(synced = false)).also { addBookmark(it.after) }
    }

    override suspend fun undoChanges(changes: List<BookmarkChange>) {
        val folderIds = storedFolders.map { it.id }.toSet()
        for (change in changes) {
            val now = storedBookmarks.firstOrNull { it.id == change.before.id } ?: continue
            change.undone(now, folderIds)?.let { addBookmark(it) }
        }
    }

    override fun sendToCloud() {
        cloudSaves += storedBookmarks.filterNot { it.synced }
        bookmarkState.update { list -> list.map { it.copy(synced = true) } }
    }

    override suspend fun loadFromCloud(
        mayLose: suspend (Unsent) -> Boolean,
        signIn: suspend () -> Unit
    ): Boolean {
        signIn()
        return true
    }

    /** What a sign-out asks about; null: everything is in the cloud. */
    var unsent: Unsent? = null

    /** When set, a sign-out throws it. */
    var signOutFailure: Exception? = null
    var signOuts = 0
        private set

    override suspend fun signOut(mayLose: suspend (Unsent) -> Boolean): Boolean {
        signOutFailure?.let { throw it }
        if (unsent?.let { mayLose(it) } == false) return false
        signOuts++
        return true
    }

    override val undosPassed = MutableSharedFlow<Unit>()

    override fun bookmarksPagingData(): Flow<PagingData<Bookmark>> =
        bookmarkState.map { PagingData.from(it) }

    /** When true, deletes and their Undo fail and change nothing. */
    var failDeletes = false

    /** The deletes whose Undo has passed, in order. */
    val stands = mutableListOf<Deletion>()

    override suspend fun delete(bookmarkIds: List<Long>, folderIds: List<Long>): Deletion {
        if (failDeletes) error("delete failed")
        val marks = storedBookmarks.filter { it.id in bookmarkIds }
        bookmarkState.update { it - marks.toSet() }
        val gone = folderIds.map { id ->
            val deleted = DeletedFolder(
                getFolderById(id),
                storedBookmarks.filter { it.folderId == id }.map {
                    BookmarkChange(it, it.copy(folderId = getFolderById(id).parentId))
                },
                getFoldersByParentId(id)
            )
            moveBookmarks(deleted.moved.map { it.before.id }, deleted.movedTo)
            moveFolders(deleted.subfolders.map { it.id }, deleted.movedTo)
            deleteFolderById(id)
            deleted
        }
        return Deletion(marks, gone)
    }

    override fun undoDelete(deletion: Deletion, onFailed: () -> Unit) {
        if (failDeletes) return onFailed()
        for (deleted in deletion.folders.asReversed()) {
            val id = deleted.folder.id
            folderState.update { list ->
                val subfolderIds = deleted.subfolders.map { it.id }
                list.map { if (it.id in subfolderIds) it.copy(parentId = id) else it } +
                    deleted.folder
            }
            bookmarkState.update { list ->
                val bookmarkIds = deleted.moved.map { it.before.id }
                list.map { if (it.id in bookmarkIds) it.copy(folderId = id) else it }
            }
        }
        bookmarkState.update { it + deletion.bookmarks }
    }

    override suspend fun takeBackSave(id: Long) = deleteStands(delete(listOf(id), emptyList()))

    override fun deleteStands(deletion: Deletion) {
        stands += deletion
    }

    override suspend fun updateBookmarkFolder(
        bookmarkId: Long,
        link: String,
        folderId: Long
    ): BookmarkChange? {
        val row = storedBookmarks.firstOrNull { it.id == bookmarkId }
            ?: getBookmarkByUrl(link)
            ?: return null
        return BookmarkChange(row, row.copy(folderId = folderId)).also { addBookmark(it.after) }
    }

    override fun getSmartCollectionBookmarks(
        collection: SmartCollection
    ): Flow<PagingData<Bookmark>> = bookmarkState.map { list ->
        PagingData.from(inCollection(list, collection), sourceLoadStates = allLoaded)
    }

    override fun getSmartCollectionCount(collection: SmartCollection): Flow<Int> =
        bookmarkState.map { inCollection(it, collection).size }.distinctUntilChanged()

    /** The bookmarks of [list] that [collection] shows, in its order, by the rules of the DAO. */
    private fun inCollection(list: List<Bookmark>, collection: SmartCollection): List<Bookmark> {
        val newest = list.sortedByDescending { it.creationDate }
        return when (collection) {
            SmartCollection.ReadLater -> newest.filter { !it.isRead }

            SmartCollection.RecentlyAdded -> newest.filter {
                it.creationDate > now() - TimeUnit.DAYS.toMillis(7)
            }

            SmartCollection.Favorites -> newest.filter { it.isFavorite }

            SmartCollection.Videos -> newest.filter {
                it.mediaType.orEmpty().contains("video", ignoreCase = true)
            }
        }
    }

    override fun getSmartCollectionsWithCounts(): Flow<List<SmartCollectionWithCount>> =
        flowOf(emptyList())

    override fun updateFavoriteStatus(url: String, isFavorite: Boolean) {
        updateBookmarksByUrl(url) { it.copy(isFavorite = isFavorite) }
    }

    override fun incrementOpenCount(url: String, timestamp: Long) {
        updateBookmarksByUrl(url) {
            it.copy(openCount = it.openCount + 1, lastOpened = timestamp, isRead = true)
        }
    }

    override suspend fun getFolderById(id: Long): BookmarkFolder = storedFolders.first {
        it.id == id
    }

    override suspend fun getFoldersByParentId(id: Long?): List<BookmarkFolder> =
        storedFolders.filter { it.parentId == id }

    suspend fun insertFolder(folder: BookmarkFolder) {
        folderState.update { list -> list.filterNot { it.id == folder.id } + folder }
    }

    override suspend fun moveFolders(ids: List<Long>, parentId: Long) {
        folderState.update { list -> list.map { if (it.id in ids) it.copy(parentId = parentId) else it } }
    }

    override suspend fun getFolders(): List<BookmarkFolder> = storedFolders

    /** A folder that goes without this screen, as in a sync. */
    suspend fun deleteFolderById(folderId: Long) {
        folderState.update { list -> list.filterNot { it.id == folderId } }
    }

    override fun observeFolder(id: Long): Flow<BookmarkFolder?> =
        folderState.map { list -> list.firstOrNull { it.id == id } }.distinctUntilChanged()

    override fun observeFolderSummaries(parentId: Long): Flow<List<FolderSummary>> = flow {
        if (failFolderList) error("folder list failed")
        emitAll(
            combine(folderState, bookmarkState) { folders, bookmarks ->
                summaries(folders, bookmarks, parentId)
            }.distinctUntilChanged()
        )
    }

    private fun summaries(
        folders: List<BookmarkFolder>,
        bookmarks: List<Bookmark>,
        parentId: Long
    ): List<FolderSummary> = folders
        .filter { it.parentId == parentId }
        .sortedBy { it.name.lowercase() }
        .map { folder ->
            FolderSummary(
                id = folder.id,
                name = folder.name,
                parentId = folder.parentId,
                bookmarkCount = bookmarks.count { it.folderId == folder.id },
                folderCount = folders.count { it.parentId == folder.id }
            )
        }

    override suspend fun createFolder(name: String, parentId: Long): BookmarkFolder {
        val id = (storedFolders.maxOfOrNull { it.id } ?: 0) + 1
        val folder = BookmarkFolder(id = id, name = name, parentId = parentId)
        folderState.update { it + folder }
        return folder
    }

    override suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int {
        if (failMoves) error("move failed")
        val moving = storedBookmarks.count { it.id in ids }
        bookmarkState.update { list ->
            list.map { if (it.id in ids) it.copy(folderId = folderId) else it }
        }
        return moving
    }

    /** Every folder stored now, read without a coroutine. */
    fun foldersNow(): List<BookmarkFolder> = storedFolders

    /** The folder that bookmark [id] is in now. */
    fun folderOf(id: Long): Long? = storedBookmarks.first { it.id == id }.folderId
}

val bookmarks = listOf(
    Bookmark(
        id = -1249962991056893400,
        rawUrl = "https://github.com/SmartToolFactory/Compose-Colorful-Sliders?utm_campaign=jetc.dev%20Newsletter&utm_medium=email&utm_source=Revue%20newsletter",
        url = "https://github.com/SmartToolFactory/Compose-Colorful-Sliders",
        title = "GitHub - SmartToolFactory/Compose-Colorful-Sliders: 🚀🌈 😍 Colorful Sliders written with Jetpack Compose that enliven default sliders with track and thumb dimensions, and gradient colors, borders, labels on top or at the bottom move with thumb and ColorfulIconSlider that can display emoji or any Composable as thumb",
        desc = "🚀🌈 😍 Colorful Sliders written with Jetpack Compose that enliven default sliders with track and thumb dimensions, and gradient colors, borders, labels on top or at the bottom move with thumb and ColorfulIconSlider that can display emoji or any Composable as thumb - GitHub - SmartToolFactory/Compose-Colorful-Sliders: 🚀🌈 😍 Colorful Sliders written with Jetpack Compose that enliven default sliders with track and thumb dimensions, and gradient colors, borders, labels on top or at the bottom move with thumb and ColorfulIconSlider that can display emoji or any Composable as thumb",
        imageUrl = "https://opengraph.githubassets.com/bab685570a982eed64b877db7ba3f18e746010fcafdf7881289549ea3e277933/SmartToolFactory/Compose-Colorful-Sliders",
        name = "GitHub",
        mediaType = "object",
        favIcon = "https://github.githubassets.com/favicons/favicon.svg",
        folderId = 5,
        creationDate = 1664828064007,
        synced = true
    ),
    Bookmark(
        id = 5327466503284867000,
        rawUrl = "https://github.com/pChochura/richtext-compose",
        url = "https://github.com/pChochura/richtext-compose",
        title = "GitHub - pChochura/richtext-compose: An all-in-one Jetpack Compose component to handle text styling inside TextFields",
        desc = "An all-in-one Jetpack Compose component to handle text styling inside TextFields - GitHub - pChochura/richtext-compose: An all-in-one Jetpack Compose component to handle text styling inside TextFields",
        imageUrl = "https://opengraph.githubassets.com/fde73995f0420d7e84b588ba83e7d4a4f68070d53dc3c39bdcaf3791bc35697b/pChochura/richtext-compose",
        name = "GitHub",
        mediaType = "object",
        favIcon = "https://github.githubassets.com/favicons/favicon.svg",
        folderId = 5,
        creationDate = 1664828064880,
        synced = true
    ),
    Bookmark(
        id = 8019278867914574000,
        rawUrl = "https://github.com/BMukhtar/linear-gradient-any-angle",
        url = "https://github.com/BMukhtar/linear-gradient-any-angle",
        title = "GitHub - BMukhtar/linear-gradient-any-angle: Linear gradient implementation with any angle for Android",
        desc = "Linear gradient implementation with any angle for Android - GitHub - BMukhtar/linear-gradient-any-angle: Linear gradient implementation with any angle for Android",
        imageUrl = "https://opengraph.githubassets.com/50ec9bfbd6c1dccdf36847b9b494097a5481a2fb47cbb811b979d2f76c336804/BMukhtar/linear-gradient-any-angle",
        name = "GitHub",
        mediaType = "object",
        favIcon = "https://github.githubassets.com/favicons/favicon.svg",
        folderId = 5,
        creationDate = 1664828065910,
        synced = true
    ),
    Bookmark(
        id = -175371738505786850,
        rawUrl = "https://github.com/hi-manshu/Kalendar?utm_campaign=jetc.dev%20Newsletter&utm_medium=email&utm_source=Revue%20newsletter",
        url = "https://github.com/hi-manshu/Kalendar",
        title = "GitHub - hi-manshu/Kalendar: An Elementary Compose Calendar",
        desc = "An Elementary Compose Calendar. Contribute to hi-manshu/Kalendar development by creating an account on GitHub.",
        imageUrl = "https://repository-images.githubusercontent.com/448952507/3fc4ea9b-ffa0-4071-b30d-c51729b52e5e",
        name = "GitHub",
        mediaType = "object",
        favIcon = "https://github.githubassets.com/favicons/favicon.svg",
        folderId = 5,
        creationDate = 1664828066631,
        synced = true
    ),
    Bookmark(
        id = 726747585210764400,
        rawUrl = "https://github.com/joaopegoraro/ComposePdfViewer?utm_campaign=jetc.dev%20Newsletter&utm_medium=email&utm_source=Revue%20newsletter",
        url = "https://github.com/joaopegoraro/ComposePdfViewer",
        title = "GitHub - joaopegoraro/ComposePdfViewer: A simple PDF Viewer for Jetpack Compose",
        desc = "A simple PDF Viewer for Jetpack Compose. Contribute to joaopegoraro/ComposePdfViewer development by creating an account on GitHub.",
        imageUrl = "https://opengraph.githubassets.com/dd53606000b8d24ccb2272b28b8ad4a417d83fef63bbf35dd3c0fa0574623114/joaopegoraro/ComposePdfViewer",
        name = "GitHub",
        mediaType = "object",
        favIcon = "https://github.githubassets.com/favicons/favicon.svg",
        folderId = 5,
        creationDate = 1664828068624,
        synced = true
    ),
    Bookmark(
        id = 1542284625108290800,
        rawUrl = "https://github.com/mohsenoid/SvgToCompose?utm_campaign=jetc.dev%20Newsletter&utm_medium=email&utm_source=Revue%20newsletter",
        url = "https://github.com/mohsenoid/SvgToCompose",
        title = "GitHub - mohsenoid/SvgToCompose: SVG path to Jetpack Compose tool",
        desc = "SVG path to Jetpack Compose tool. Contribute to mohsenoid/SvgToCompose development by creating an account on GitHub.",
        imageUrl = "https://opengraph.githubassets.com/c5c70e43d288681213f2abdd28e712fbf27db8689d7ac6ac64405eba3b50ee85/mohsenoid/SvgToCompose",
        name = "GitHub",
        mediaType = "object",
        favIcon = "https://github.githubassets.com/favicons/favicon.svg",
        folderId = 5,
        creationDate = 1664828069362,
        synced = true
    )
)

val folders: List<BookmarkFolder> = listOf(
    BookmarkFolder(
        id = 5,
        name = "Home",
        parentId = 1
    )
)

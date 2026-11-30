// The bookmark fixtures below keep their real URLs, titles and descriptions on one line each.
@file:Suppress("ktlint:standard:max-line-length")

package xyz.graphitenerd.tassel

import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import xyz.graphitenerd.tassel.data.BookmarkId
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount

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

    override fun getAllBookmarks(): Flow<List<Bookmark>> = bookmarkState

    override suspend fun getAllBookmarkIds(): List<Long> = storedBookmarks.map { it.id }

    override suspend fun searchBookmarks(query: String): List<Bookmark> =
        storedBookmarks.filter { it.rawUrl.contains(query) || it.title.orEmpty().contains(query) }

    override fun observeSearch(query: String): Flow<List<Bookmark>> = flow {
        searchCount++
        if (failSearch) error("search failed")
        val needle = query.trim()
        emitAll(
            bookmarkState.map { list ->
                list.filter { bookmark ->
                    listOf(bookmark.title, bookmark.url, bookmark.rawUrl, bookmark.desc)
                        .any { it.orEmpty().contains(needle, ignoreCase = true) }
                }.sortedByDescending { it.creationDate }
            }
        )
    }

    override fun countBookmarks(): Flow<Int> = bookmarkState.map { it.size }.distinctUntilChanged()

    override suspend fun addBookmark(bookmark: Bookmark): Long {
        bookmarkState.update { list -> list.filterNot { it.rawUrl == bookmark.rawUrl } + bookmark }
        return bookmark.id
    }

    override suspend fun addBookmarks(bookmarks: List<Bookmark>) {
        bookmarks.forEach { addBookmark(it) }
    }

    override fun getRecentBookmarks(): Flow<List<Bookmark>> =
        bookmarkState.map { list -> list.sortedByDescending { it.creationDate }.take(20) }

    override suspend fun getBookmarkById(id: Long): Bookmark = storedBookmarks.first { it.id == id }

    override suspend fun getBookmarkByUrl(rawUrl: String): Bookmark? =
        storedBookmarks.firstOrNull { it.rawUrl == rawUrl }

    override suspend fun getBookmarksById(ids: List<Long>): List<Bookmark> =
        storedBookmarks.filter { it.id in ids }

    override suspend fun getLastSavedBookmark(time: Long): List<Bookmark> =
        storedBookmarks.filter { it.creationDate > time }

    override fun getBookmarksByFolders(id: Long): Flow<List<Bookmark>> =
        bookmarkState.map { list -> list.filter { it.folderId == id } }.distinctUntilChanged()

    override suspend fun getBookmarksByFolderId(folderId: Long): List<Bookmark> =
        storedBookmarks.filter { it.folderId == folderId }

    override fun syncBookmarksToCloud() = Unit

    /** Every bookmark sent to the cloud, in order. */
    val cloudSaves = mutableListOf<Bookmark>()

    override suspend fun saveBookmarkToCloud(bookmark: Bookmark) {
        cloudSaves += bookmark
    }

    override suspend fun saveAndSyncBookmark(bookmark: Bookmark) {
        addBookmark(bookmark)
    }

    override suspend fun syncUnsyncedBookmarks() = Unit

    override fun syncBookmarksFromCloud(onComplete: () -> Unit) = onComplete()

    override fun bookmarksPagingData(): Flow<PagingData<Bookmark>> =
        bookmarkState.map { PagingData.from(it) }

    override suspend fun deleteBookmark(bookmarks: List<Bookmark>) {
        bookmarkState.update { list ->
            list.filterNot { stored -> bookmarks.any { it.rawUrl == stored.rawUrl } }
        }
    }

    override suspend fun deleteBookmark(bookmarkIds: Array<BookmarkId>) {
        val ids = bookmarkIds.map { it.id }
        bookmarkState.update { list -> list.filterNot { it.id in ids } }
    }

    override suspend fun updateBookmarkFolder(bookmarkId: Long, folderId: Long) {
        bookmarkState.update { list ->
            list.map { if (it.id == bookmarkId) it.copy(folderId = folderId) else it }
        }
    }

    override fun getSmartCollectionBookmarks(
        collection: SmartCollection
    ): Flow<PagingData<Bookmark>> = bookmarkState.map { list ->
        PagingData.from(inCollection(list, collection), sourceLoadStates = loaded)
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

            SmartCollection.MostVisited -> list.filter { it.openCount > 0 }
                .sortedWith(
                    compareByDescending<Bookmark> { it.openCount }
                        .thenByDescending { it.lastOpened ?: 0 }
                ).take(50)

            SmartCollection.Videos -> newest.filter {
                it.mediaType.orEmpty().contains("video", ignoreCase = true)
            }

            SmartCollection.RecentlyViewed -> list.filter {
                (it.lastOpened ?: 0) > now() - TimeUnit.DAYS.toMillis(1)
            }.sortedByDescending { it.lastOpened }
        }
    }

    override fun getSmartCollectionsWithCounts(): Flow<List<SmartCollectionWithCount>> =
        flowOf(emptyList())

    override fun updateReadStatus(url: String, isRead: Boolean) {
        updateBookmarksByUrl(url) { it.copy(isRead = isRead) }
    }

    override fun updateFavoriteStatus(url: String, isFavorite: Boolean) {
        updateBookmarksByUrl(url) { it.copy(isFavorite = isFavorite) }
    }

    override fun incrementOpenCount(url: String, timestamp: Long) {
        updateBookmarksByUrl(url) { it.copy(openCount = it.openCount + 1, lastOpened = timestamp) }
    }

    override suspend fun getFolderById(id: Long): BookmarkFolder = storedFolders.first {
        it.id == id
    }

    override suspend fun getFoldersByParentId(id: Long?): List<BookmarkFolder> =
        storedFolders.filter { it.parentId == id }

    override suspend fun getFolderByName(name: String): BookmarkFolder =
        storedFolders.first { it.name == name }

    override suspend fun insertFolder(folder: BookmarkFolder) {
        folderState.update { list -> list.filterNot { it.id == folder.id } + folder }
    }

    override suspend fun updateFolders(folders: List<BookmarkFolder>) {
        folders.forEach { insertFolder(it) }
    }

    override suspend fun deleteFolder(folder: BookmarkFolder) {
        deleteFolderById(folder.id)
    }

    override suspend fun getFolders(): List<BookmarkFolder> = storedFolders

    override fun syncFoldersToCloud() = Unit

    override fun syncFoldersFromCloud(onComplete: () -> Unit) = onComplete()

    override suspend fun saveAndSyncFolder(folder: BookmarkFolder) {
        insertFolder(folder)
    }

    override suspend fun deleteFolderById(folderId: Long) {
        folderState.update { list -> list.filterNot { it.id == folderId } }
    }

    override suspend fun getFolderSummaries(parentId: Long): List<FolderSummary> =
        summaries(storedFolders, storedBookmarks, parentId)

    override fun observeFolder(id: Long): Flow<BookmarkFolder?> =
        folderState.map { list -> list.firstOrNull { it.id == id } }.distinctUntilChanged()

    override fun observeChildFolders(parentId: Long): Flow<List<BookmarkFolder>> =
        folderState.map { list ->
            list.filter { it.parentId == parentId }.sortedBy { it.name.lowercase() }
        }.distinctUntilChanged()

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

private val loaded = LoadStates(
    refresh = LoadState.NotLoading(endOfPaginationReached = true),
    prepend = LoadState.NotLoading(endOfPaginationReached = true),
    append = LoadState.NotLoading(endOfPaginationReached = true)
)

object BoolAsStringSerializer : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("synced", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Boolean {
        val string = decoder.decodeString()
        return if (string.toInt() == 1) true else false
    }

    override fun serialize(encoder: Encoder, value: Boolean) {
        val string = if (value) 1 else 0
        encoder.encodeString(string.toString())
    }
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

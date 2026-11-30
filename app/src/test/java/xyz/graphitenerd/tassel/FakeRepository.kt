// The bookmark fixtures below keep their real URLs, titles and descriptions on one line each.
@file:Suppress("ktlint:standard:max-line-length")

package xyz.graphitenerd.tassel

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
 * and [seedFolders] ([bookmarks] and [folders] by default).
 */
class FakeRepository(
    seedBookmarks: List<Bookmark> = bookmarks,
    seedFolders: List<BookmarkFolder> = folders
) : IBookmarkRepository,
    IFolderRepository {

    private val storedBookmarks = seedBookmarks.toMutableList()
    private val storedFolders = seedFolders.toMutableList()

    /** When true, [moveBookmarks] throws and moves nothing, as a failed database write would. */
    var failMoves = false

    override fun getAllBookmarks(): Flow<List<Bookmark>> = flowOf(storedBookmarks.toList())

    override suspend fun getAllBookmarkIds(): List<Long> = storedBookmarks.map { it.id }

    override suspend fun searchBookmarks(query: String): List<Bookmark> =
        storedBookmarks.filter { it.rawUrl.contains(query) || it.title.orEmpty().contains(query) }

    override fun countBookmarks(): Flow<Int> = flowOf(storedBookmarks.size)

    override suspend fun addBookmark(bookmark: Bookmark): Long {
        storedBookmarks.removeAll { it.rawUrl == bookmark.rawUrl }
        storedBookmarks.add(bookmark)
        return bookmark.id
    }

    override suspend fun addBookmarks(bookmarks: List<Bookmark>) {
        bookmarks.forEach { addBookmark(it) }
    }

    override fun getRecentBookmarks(): Flow<List<Bookmark>> =
        flowOf(storedBookmarks.sortedByDescending { it.creationDate }.take(20))

    override suspend fun getBookmarkById(id: Long): Bookmark = storedBookmarks.first { it.id == id }

    override suspend fun getBookmarksById(ids: List<Long>): List<Bookmark> = storedBookmarks.filter {
        it.id in
            ids
    }

    override suspend fun getLastSavedBookmark(time: Long): List<Bookmark> = storedBookmarks.filter {
        it.creationDate >
            time
    }

    override fun getBookmarksByFolders(id: Long): Flow<List<Bookmark>> =
        flowOf(storedBookmarks.filter { it.folderId == id })

    override suspend fun getBookmarksByFolderId(folderId: Long): List<Bookmark> =
        storedBookmarks.filter { it.folderId == folderId }

    override fun syncBookmarksToCloud() = Unit

    override suspend fun saveBookmarkToCloud(bookmark: Bookmark) = Unit

    override suspend fun saveAndSyncBookmark(bookmark: Bookmark) {
        addBookmark(bookmark)
    }

    override suspend fun syncUnsyncedBookmarks() = Unit

    override fun syncBookmarksFromCloud(onComplete: () -> Unit) = onComplete()

    override fun bookmarksPagingData(): Flow<PagingData<Bookmark>> =
        flowOf(PagingData.from(storedBookmarks.toList()))

    override suspend fun deleteBookmark(bookmarks: List<Bookmark>) {
        storedBookmarks.removeAll { stored -> bookmarks.any { it.rawUrl == stored.rawUrl } }
    }

    override suspend fun deleteBookmark(bookmarkIds: Array<BookmarkId>) {
        val ids = bookmarkIds.map { it.id }
        storedBookmarks.removeAll { it.id in ids }
    }

    override suspend fun updateBookmarkFolder(bookmarkId: Long, folderId: Long) {
        storedBookmarks.filter { it.id == bookmarkId }.forEach { it.folderId = folderId }
    }

    override fun getSmartCollectionBookmarks(
        collection: SmartCollection
    ): Flow<PagingData<Bookmark>> = flowOf(PagingData.empty())

    override fun getSmartCollectionCount(collection: SmartCollection): Flow<Int> = flowOf(0)

    override fun getSmartCollectionsWithCounts(): Flow<List<SmartCollectionWithCount>> =
        flowOf(emptyList())

    override fun updateReadStatus(url: String, isRead: Boolean) {
        storedBookmarks.filter { it.rawUrl == url }.forEach { it.isRead = isRead }
    }

    override fun updateFavoriteStatus(url: String, isFavorite: Boolean) {
        storedBookmarks.filter { it.rawUrl == url }.forEach { it.isFavorite = isFavorite }
    }

    override fun incrementOpenCount(url: String, timestamp: Long) {
        storedBookmarks.filter { it.rawUrl == url }.forEach {
            it.openCount += 1
            it.lastOpened = timestamp
        }
    }

    override fun getFolderById(id: Long): BookmarkFolder = storedFolders.first { it.id == id }

    override fun getFoldersByParentId(id: Long?): List<BookmarkFolder> = storedFolders.filter {
        it.parentId ==
            id
    }

    override fun getFolderByName(name: String): BookmarkFolder = storedFolders.first {
        it.name ==
            name
    }

    override fun insertFolder(folder: BookmarkFolder) {
        storedFolders.removeAll { it.id == folder.id }
        storedFolders.add(folder)
    }

    override fun updateFolders(folders: List<BookmarkFolder>) {
        folders.forEach { insertFolder(it) }
    }

    override fun deleteFolder(folder: BookmarkFolder) {
        storedFolders.removeAll { it.id == folder.id }
    }

    override fun getFolders(): List<BookmarkFolder> = storedFolders.toList()

    override fun syncFoldersToCloud() = Unit

    override fun syncFoldersFromCloud(onComplete: () -> Unit) = onComplete()

    override suspend fun saveAndSyncFolder(folder: BookmarkFolder) {
        insertFolder(folder)
    }

    override suspend fun deleteFolderById(folderId: Long) {
        storedFolders.removeAll { it.id == folderId }
    }

    override fun getFolderSummaries(parentId: Long): List<FolderSummary> = storedFolders
        .filter { it.parentId == parentId }
        .sortedBy { it.name.lowercase() }
        .map { folder ->
            FolderSummary(
                id = folder.id,
                name = folder.name,
                parentId = folder.parentId,
                bookmarkCount = storedBookmarks.count { it.folderId == folder.id },
                folderCount = storedFolders.count { it.parentId == folder.id }
            )
        }

    override suspend fun createFolder(name: String, parentId: Long): BookmarkFolder {
        val id = (storedFolders.maxOfOrNull { it.id } ?: 0) + 1
        val folder = BookmarkFolder(id = id, name = name, parentId = parentId)
        storedFolders.add(folder)
        return folder
    }

    override suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int {
        if (failMoves) error("move failed")
        val moving = storedBookmarks.filter { it.id in ids }
        moving.forEach { it.folderId = folderId }
        return moving.size
    }

    /** The folder that bookmark [id] is in now. */
    fun folderOf(id: Long): Long? = storedBookmarks.first { it.id == id }.folderId
}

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

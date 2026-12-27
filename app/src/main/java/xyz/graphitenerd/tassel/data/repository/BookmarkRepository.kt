package xyz.graphitenerd.tassel.data.repository

import android.util.Log
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.BookmarkDao
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.model.Unsent

@Singleton
class BookmarkRepository @Inject constructor(
    private val bookmarkDao: BookmarkDao,
    private val cloud: CloudSync,
    private val deletions: Deletions,
    private val scope: CoroutineScope
) : IBookmarkRepository {

    override suspend fun getAllBookmarkIds(): List<Long> = bookmarkDao.getAllBookmarkIds()

    override fun observeSearch(query: String, limit: Int): Flow<List<Bookmark>> =
        bookmarkDao.observeSearch("%" + escapeLike(query.trim()) + "%", limit)

    override suspend fun addBookmark(bookmark: Bookmark) = bookmarkDao.addBookmark(bookmark)

    override suspend fun getBookmarkById(id: Long) = bookmarkDao.getBookmarkById(id)

    override suspend fun getBookmarksById(ids: List<Long>) = bookmarkDao.getBookmarksById(ids)

    override suspend fun delete(bookmarkIds: List<Long>, folderIds: List<Long>): Deletion =
        deletions.delete(bookmarkIds, folderIds)

    override suspend fun takeBackSave(id: Long) =
        deleteStands(deletions.delete(listOf(id), emptyList(), onlyOwnSaves = true))

    override fun undoDelete(deletion: Deletion, onFailed: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                deletions.undo(deletion)
                sendToCloud()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The kind alone: the message can hold a link.
                Log.w("Tassel", "An undo failed: ${e.javaClass.simpleName}")
                onFailed()
            }
        }
    }

    override fun deleteStands(deletion: Deletion) {
        deletions.close(deletion)
        sendToCloud()
    }

    override fun getBookmarksByFolders(id: Long) = bookmarkDao.getBookmarksByFolder(id)

    override suspend fun saveBookmark(bookmark: Bookmark) =
        bookmarkDao.saveChange(bookmark, System.currentTimeMillis())

    override suspend fun saveIfFree(bookmark: Bookmark, isNew: Boolean): Bookmark? =
        bookmarkDao.saveIfFree(bookmark, isNew, System.currentTimeMillis())

    override suspend fun edit(
        id: Long,
        shown: Bookmark?,
        change: (Bookmark) -> Bookmark
    ): Bookmark? = bookmarkDao.edit(id, shown, System.currentTimeMillis(), change)

    override suspend fun saveAgain(rawUrl: String): Bookmark? =
        bookmarkDao.saveAgain(rawUrl, System.currentTimeMillis())

    override suspend fun fillIn(id: Long, fill: (Bookmark) -> Bookmark): BookmarkChange? =
        bookmarkDao.fillIn(id, fill)

    override suspend fun undoChanges(changes: List<BookmarkChange>) {
        bookmarkDao.undoChanges(changes)
        sendToCloud()
    }

    override fun sendToCloud() = cloud.send()

    override suspend fun loadFromCloud(
        mayLose: suspend (Unsent) -> Boolean,
        signIn: suspend () -> Unit
    ): Boolean = cloud.download(mayLose, signIn)

    override suspend fun signOut(mayLose: suspend (Unsent) -> Boolean): Boolean =
        cloud.signOut(mayLose)

    override val undosPassed: Flow<Unit> = deletions.undosPassed

    override fun bookmarksPagingData(): Flow<PagingData<Bookmark>> = Pager(
        config = PagingConfig(pageSize = 20),
        pagingSourceFactory = { bookmarkDao.bookmarksPagingSource() }
    ).flow

    // Smart Collections Implementation

    override fun getSmartCollectionBookmarks(
        collection: SmartCollection
    ): Flow<PagingData<Bookmark>> {
        val pagingSourceFactory = when (collection) {
            is SmartCollection.ReadLater -> {
                { bookmarkDao.getUnreadBookmarks() }
            }

            is SmartCollection.RecentlyAdded -> {
                val sevenDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7);
                { bookmarkDao.getRecentlyAddedBookmarks(sevenDaysAgo) }
            }

            is SmartCollection.Favorites -> {
                { bookmarkDao.getFavoriteBookmarks() }
            }

            is SmartCollection.Videos -> {
                { bookmarkDao.getVideoBookmarks() }
            }
        }

        return Pager(
            config = PagingConfig(pageSize = 20),
            pagingSourceFactory = pagingSourceFactory
        ).flow
    }

    override fun getSmartCollectionCount(collection: SmartCollection): Flow<Int> =
        when (collection) {
            is SmartCollection.ReadLater -> bookmarkDao.countUnreadBookmarks()

            is SmartCollection.RecentlyAdded -> {
                val sevenDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
                bookmarkDao.countRecentlyAddedBookmarks(sevenDaysAgo)
            }

            is SmartCollection.Favorites -> bookmarkDao.countFavoriteBookmarks()

            is SmartCollection.Videos -> bookmarkDao.countVideoBookmarks()
        }

    override fun getSmartCollectionsWithCounts(): Flow<List<SmartCollectionWithCount>> {
        val collections = SmartCollection.getAll()
        val countFlows = collections.map { collection ->
            getSmartCollectionCount(collection)
        }

        return combine(countFlows) { counts ->
            collections.mapIndexed { index, collection ->
                SmartCollectionWithCount(collection, counts[index])
            }
        }
    }

    override fun updateFavoriteStatus(url: String, isFavorite: Boolean) {
        scope.launch(Dispatchers.IO) {
            bookmarkDao.updateFavoriteStatus(url, isFavorite, System.currentTimeMillis())
            sendToCloud()
        }
    }

    override fun incrementOpenCount(url: String, timestamp: Long) {
        scope.launch(Dispatchers.IO) {
            bookmarkDao.incrementOpenCount(url, timestamp)
            sendToCloud()
        }
    }

    // Nothing is sent here: the share card sends the final bookmark when it closes, and not when
    // the save was undone.
    override suspend fun updateBookmarkFolder(
        bookmarkId: Long,
        link: String,
        folderId: Long
    ): BookmarkChange? =
        bookmarkDao.moveSaved(bookmarkId, link, folderId, System.currentTimeMillis())

    override suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int {
        val moved = bookmarkDao.moveBookmarks(ids, folderId, System.currentTimeMillis())
        if (moved > 0) sendToCloud()
        return moved
    }
}

/** [text] with the `LIKE` wildcards `%` and `_` and the escape `\` taken literally. */
internal fun escapeLike(text: String): String =
    text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

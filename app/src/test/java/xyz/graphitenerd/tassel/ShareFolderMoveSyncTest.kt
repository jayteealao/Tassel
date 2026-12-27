package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl

/**
 * A folder change on the share card stays on this phone: the card uploads the final bookmark when
 * it closes, and not at all when the save is undone, so the move itself must send nothing.
 */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ShareFolderMoveSyncTest {

    private lateinit var db: AppDatabase
    private lateinit var storage: StorageServiceImpl
    private lateinit var scope: CoroutineScope
    private lateinit var bookmarks: BookmarkRepository

    @Before
    fun seed() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        storage = mock(StorageServiceImpl::class.java)
        val account = mock(AccountServiceImpl::class.java)
        `when`(account.hasUser()).thenReturn(true)
        `when`(account.getUserId()).thenReturn("user")
        `when`(storage.isUserSet()).thenReturn(true)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        bookmarks = BookmarkRepository(db.bookmarkDao(), storage, account, scope)
        val folders = FolderRepository(db.folderDao(), storage, account, scope)
        runBlocking {
            folders.insertFolder(BookmarkFolder(id = 1, name = "HOME", parentId = null))
            folders.insertFolder(BookmarkFolder(id = 20, name = "Work", parentId = 1))
            bookmarks.addBookmark(
                Bookmark(id = 7, rawUrl = "https://example.com/a", title = "A", folderId = 1, synced = true)
            )
        }
    }

    @After
    fun close() {
        scope.cancel()
        db.close()
    }

    @Test
    fun a_folder_change_moves_the_bookmark_and_sends_nothing_to_the_cloud() {
        runBlocking { bookmarks.updateBookmarkFolder(7, 20) }
        // An upload runs in the app's scope after the move has returned, so wait for all of its work.
        awaitWorkOf(scope)

        val moved = runBlocking { bookmarks.getBookmarkById(7) }
        assertEquals(20L, moved.folderId)
        assertFalse("the moved bookmark waits for the card's own upload", moved.synced)
        val uploads = mockingDetails(storage).invocations.count { it.method.name == "saveBookmark" }
        assertEquals("cloud uploads made by the move", 0, uploads)
    }

    /** Returns once [scope] has nothing left to run, the work that its own work started included. */
    private fun awaitWorkOf(scope: CoroutineScope) = runBlocking {
        withTimeout(30_000) {
            while (true) {
                val running = scope.coroutineContext.job.children.toList()
                if (running.isEmpty()) break
                running.joinAll()
            }
        }
    }
}

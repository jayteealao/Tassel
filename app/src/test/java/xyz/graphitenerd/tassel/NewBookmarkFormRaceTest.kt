package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl

/**
 * The edit form, run as the app runs it: its transform and its loads on [Dispatchers.IO], opened
 * many times in a row. Each form must end up showing the bookmark's own folder and its edit id.
 */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class NewBookmarkFormRaceTest {

    private lateinit var db: AppDatabase
    private lateinit var bookmarks: BookmarkRepository
    private lateinit var folders: FolderRepository

    @Before
    fun seed() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val scope = CoroutineScope(Dispatchers.IO)
        bookmarks = BookmarkRepository(
            db.bookmarkDao(),
            mock(StorageServiceImpl::class.java),
            mock(AccountServiceImpl::class.java),
            scope
        )
        folders = FolderRepository(
            db.folderDao(),
            mock(StorageServiceImpl::class.java),
            mock(AccountServiceImpl::class.java),
            scope
        )
        runBlocking {
            folders.insertFolder(BookmarkFolder(id = 1, name = "HOME", parentId = null))
            folders.insertFolder(BookmarkFolder(id = 20, name = "Work", parentId = 1))
            bookmarks.addBookmark(
                Bookmark(id = 7, rawUrl = "https://example.com/a", title = "A", folderId = 20)
            )
        }
    }

    @After
    fun close() = db.close()

    @Test
    fun every_edit_form_shows_the_bookmarks_own_folder() {
        val misses = mutableListOf<String>()
        repeat(RUNS) { run ->
            val vm = NewBookmarkViewModel(
                bookmarks,
                folders,
                Dispatchers.IO,
                SavedStateHandle(),
                TasselRoute.EditBookmark(7)
            )
            val deadline = System.nanoTime() + 10_000_000_000L
            var state = vm.form.value
            while (!(state.isEdit && state.folderId == 20L) && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(2)
                state = vm.form.value
            }
            if (!(state.isEdit && state.folderId == 20L)) misses += "run $run: $state"
        }
        assertEquals("forms that never showed their folder: $misses", 0, misses.size)
    }

    private companion object {
        const val RUNS = 300
    }
}

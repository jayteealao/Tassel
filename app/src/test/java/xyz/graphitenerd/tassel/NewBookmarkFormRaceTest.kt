package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.navigation.TasselRoute

/**
 * The edit form, run as the app runs it: its transform and its loads on [Dispatchers.IO], opened
 * many times in a row. Each form must end up showing the bookmark's own folder and its edit id.
 * One miss fails the test. After [MAX_MISSES] it opens no more forms: each miss takes 10 seconds.
 */
@RunWith(AndroidJUnit4::class)
class NewBookmarkFormRaceTest {

    private lateinit var db: AppDatabase
    private lateinit var bookmarks: BookmarkRepository
    private lateinit var folders: FolderRepository

    @Before
    fun seed() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val scope = CoroutineScope(Dispatchers.IO)
        bookmarks = signedOutBookmarks(db, scope)
        folders = FolderRepository(db.folderDao(), signedOutSync(db, scope))
        runBlocking {
            db.folderDao().insertFolder(BookmarkFolder(id = 1, name = "HOME", parentId = null))
            db.folderDao().insertFolder(BookmarkFolder(id = 20, name = "Work", parentId = 1))
            db.bookmarkDao().addBookmark(
                Bookmark(id = 7, rawUrl = "https://example.com/a", title = "A", folderId = 20)
            )
        }
    }

    @After
    fun close() = db.close()

    @Test
    fun every_edit_form_shows_the_bookmarks_own_folder() {
        val misses = mutableListOf<String>()
        val work = BackgroundWork()
        var opened = 0
        while (opened < RUNS && misses.size < MAX_MISSES) {
            val run = opened++
            val vm = bookmarkForm(
                bookmarks,
                folders,
                work,
                SavedStateHandle(),
                TasselRoute.EditBookmark(7)
            )
            val deadline = System.nanoTime() + 10_000_000_000L
            var state = vm.form.value
            while (!(state.isEdit && state.folderId == 20L) && System.nanoTime() < deadline) {
                val done = work.isDoneAfter { shadowOf(Looper.getMainLooper()).idle() }
                if (done) Thread.sleep(2) else work.awaitEnd(2)
                state = vm.form.value
            }
            if (!(state.isEdit && state.folderId == 20L)) misses += "run $run: $state"
            // A form left open hears of each change of every later one, also in the tests after this.
            vm.viewModelScope.cancel()
        }
        assertEquals(
            "forms that never showed their folder, of $opened opened (at most $RUNS): $misses",
            0,
            misses.size
        )
    }

    private companion object {
        const val RUNS = 300
        const val MAX_MISSES = 3
    }
}

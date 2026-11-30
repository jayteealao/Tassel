package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.BookmarkFormState
import xyz.graphitenerd.tassel.screens.create.FormEvent
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.screens.folders.FolderEvent
import xyz.graphitenerd.tassel.screens.folders.FolderSelection
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl

/**
 * What a person did on a screen comes back after the system closes the app: a new ViewModel built
 * on the handle restored from the saved bundle holds the same state. Across a configuration change
 * the same ViewModel instance is kept, so its state stays by construction.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ScreenStateRestoreTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dispatcher get() = mainDispatcherRule.testDispatcher

    @Test
    fun recents_selection_and_query_come_back() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(dispatcher)
            .build()
        try {
            val storage = mock(StorageServiceImpl::class.java)
            val account = mock(AccountServiceImpl::class.java)
            val scope = TestScope(dispatcher)
            val bookmarks = BookmarkRepository(db.bookmarkDao(), storage, account, scope)
            val folders = FolderRepository(db.folderDao(), storage, account, scope)
            fun build(handle: SavedStateHandle) =
                BookmarkViewModel(bookmarks, folders, storage, account, handle, dispatcher)

            val handle = SavedStateHandle()
            val first = build(handle)
            settle()
            first.onEvent(RecentsEvent.ToggleSelectionMode)
            first.onEvent(RecentsEvent.SelectBookmark(11L, isSelected = false))
            first.onEvent(RecentsEvent.SelectBookmark(12L, isSelected = false))
            first.onEvent(RecentsEvent.QueryChanged("rust"))
            awaitState(first.searchScreenState) { it.searchQuery == "rust" }
            assertEquals(listOf(11L, 12L), first.recentScreenState.value.selectedBookmarks)

            val second = build(handle.recreated())
            awaitState(second.searchScreenState) { it.searchQuery == "rust" }

            assertEquals(listOf(11L, 12L), second.recentScreenState.value.selectedBookmarks)
            assertTrue(second.recentScreenState.value.isSelectionMode)
            assertEquals("rust", second.searchScreenState.value.searchQuery)
        } finally {
            db.close()
        }
    }

    @Test
    fun a_folder_selection_comes_back() {
        val repo = FakeRepository()
        val handle = SavedStateHandle()
        val first = FolderViewModel(repo, repo, dispatcher, handle, 1L)
        settle()
        first.onEvent(FolderEvent.EnterSelectionMode)
        first.onEvent(FolderEvent.ToggleFolder(20L))
        first.onEvent(FolderEvent.ToggleBookmark(7L))
        val expected =
            FolderSelection(folders = listOf(20L), bookmarks = listOf(7L), isSelectionMode = true)
        assertEquals(expected, awaitState(first.selection) { it == expected })

        val second = FolderViewModel(repo, repo, dispatcher, handle.recreated(), 1L)

        assertEquals(expected, awaitState(second.selection) { it == expected })
    }

    @Test
    fun the_typed_form_comes_back_and_the_route_is_not_applied_again() {
        val repo = FakeRepository()
        val route = TasselRoute.AddBookmark(1L)
        val handle = SavedStateHandle()
        val first = NewBookmarkViewModel(repo, repo, dispatcher, handle, route)
        settle()
        // Typed into the fields, as a person does.
        first.addressField.setTextAndPlaceCursorAtEnd("https://example.com/rust")
        first.titleField.setTextAndPlaceCursorAtEnd("Rust notes")
        first.onEvent(FormEvent.FolderChosen(20L, "Work"))
        val expected = BookmarkFormState(
            address = "https://example.com/rust",
            title = "Rust notes",
            folderId = 20L,
            folderLabel = "Work"
        )
        assertEquals(expected, awaitState(first.form) { it == expected })

        val second = NewBookmarkViewModel(repo, repo, dispatcher, handle.recreated(), route)
        awaitState(second.form) { it == expected }
        // Starting the route again would move the form back to Home.
        settle()

        assertEquals(expected, second.form.value)
        assertEquals("https://example.com/rust", second.addressField.text.toString())
        assertEquals("Rust notes", second.titleField.text.toString())
    }

    private fun settle() {
        repeat(3) {
            Snapshot.sendApplyNotifications()
            dispatcher.scheduler.advanceUntilIdle()
        }
    }

    /** The value of [state] once [ready] holds, or its last value after five seconds. */
    private fun <T> awaitState(state: State<T>, ready: (T) -> Boolean): T {
        val deadline = System.nanoTime() + 5_000_000_000L
        settle()
        while (!ready(state.value) && System.nanoTime() < deadline) {
            Thread.sleep(5)
            settle()
        }
        return state.value
    }
}

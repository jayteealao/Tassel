package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.annotation.Config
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
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ScreenStateRestoreTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dispatcher get() = mainDispatcherRule.testDispatcher

    @Test
    fun recents_selection_comes_back() {
        val repo = FakeRepository()
        val storage = mock(StorageServiceImpl::class.java)
        val account = mock(AccountServiceImpl::class.java)
        fun build(handle: SavedStateHandle) =
            BookmarkViewModel(repo, repo, storage, account, handle, dispatcher)

        val expected = setOf(11L, 12L)
        val handle = SavedStateHandle()
        val first = build(handle)
        dispatcher.settle()
        first.onEvent(RecentsEvent.ToggleSelectionMode)
        first.onEvent(RecentsEvent.SelectBookmark(11L, isSelected = false))
        first.onEvent(RecentsEvent.SelectBookmark(12L, isSelected = false))
        val before = dispatcher.awaitState(first.recentScreenState) {
            it.selectedBookmarks == expected
        }
        assertEquals(expected, before.selectedBookmarks)

        val second = build(handle.recreated())
        val after = dispatcher.awaitState(second.recentScreenState) {
            it.selectedBookmarks == expected
        }

        assertEquals(expected, after.selectedBookmarks)
        assertTrue(after.isSelectionMode)
    }

    @Test
    fun a_folder_selection_comes_back() {
        val repo = FakeRepository()
        val handle = SavedStateHandle()
        val first = FolderViewModel(repo, repo, dispatcher, handle, 1L)
        dispatcher.settle()
        first.onEvent(FolderEvent.EnterSelectionMode)
        first.onEvent(FolderEvent.ToggleFolder(20L))
        first.onEvent(FolderEvent.ToggleBookmark(7L))
        val expected =
            FolderSelection(folders = setOf(20L), bookmarks = setOf(7L), isSelectionMode = true)
        assertEquals(expected, dispatcher.awaitState(first.selection) { it == expected })

        val second = FolderViewModel(repo, repo, dispatcher, handle.recreated(), 1L)

        assertEquals(expected, dispatcher.awaitState(second.selection) { it == expected })
    }

    @Test
    fun the_typed_form_comes_back_and_the_route_is_not_applied_again() {
        val repo = FakeRepository()
        val route = TasselRoute.AddBookmark(1L)
        val handle = SavedStateHandle()
        val first = NewBookmarkViewModel(repo, repo, dispatcher, handle, route)
        dispatcher.settle()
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
        assertEquals(expected, dispatcher.awaitState(first.form) { it == expected })

        val second = NewBookmarkViewModel(repo, repo, dispatcher, handle.recreated(), route)
        dispatcher.awaitState(second.form) { it == expected }
        // Starting the route again would move the form back to Home.
        dispatcher.settle()

        assertEquals(expected, second.form.value)
        assertEquals("https://example.com/rust", second.addressField.text.toString())
        assertEquals("Rust notes", second.titleField.text.toString())
    }
}

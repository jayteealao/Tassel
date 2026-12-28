package xyz.graphitenerd.tassel

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.AddBookmarkScreen
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Add and Edit with a link that a saved bookmark has: the form says so, and that bookmark stays. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SavedLinkFormTest {

    @get:Rule
    val compose = createComposeRule()

    // A host that never resolves: no test here reaches a page.
    private val saved = Bookmark(
        id = 21,
        rawUrl = "https://saved.invalid",
        title = "The saved title",
        folderId = 2,
        creationDate = 1_000,
        isRead = true,
        synced = true
    )
    private val other = Bookmark(id = 22, rawUrl = "https://other.invalid", title = "Other", folderId = 1)
    private val repo = FakeRepository(listOf(saved, other), rustFolders)
    private var closed = 0

    private fun open(route: TasselRoute): NewBookmarkViewModel {
        val vm = bookmarkForm(repo, repo, UnconfinedTestDispatcher(), SavedStateHandle(), route)
        compose.setContent {
            TasselTheme(darkTheme = false) { AddBookmarkScreen(vm, onBack = { closed++ }) }
        }
        return vm
    }

    private fun stored(id: Long) = runBlocking { repo.getBookmarkById(id) }

    /** Types the saved link and another title in Add, and saves. */
    private fun addTheSavedLink(): NewBookmarkViewModel {
        val vm = open(TasselRoute.AddBookmark(4))
        compose.waitUntil(5_000) { vm.form.value.folderId == 4L }
        vm.addressField.setTextAndPlaceCursorAtEnd("saved.invalid")
        vm.titleField.setTextAndPlaceCursorAtEnd("Another title")
        compose.waitForIdle()
        compose.onNodeWithText("Save bookmark").performClick()
        compose.waitUntil(10_000) { !vm.uiState.value.isSaving }
        compose.waitForIdle()
        return vm
    }

    @Test
    fun adding_a_saved_link_leaves_the_bookmark_and_says_where_it_is() {
        val vm = addTheSavedLink()

        assertEquals(saved, stored(21))
        assertEquals(0, closed)
        compose.onNodeWithText("Already saved in Rust").assertExists()

        // The message is about that link: with another one it goes.
        vm.addressField.setTextAndPlaceCursorAtEnd("new.invalid")
        compose.awaitGone("Already saved in Rust")
    }

    @Test
    fun the_message_goes_when_the_phone_is_emptied() {
        addTheSavedLink()
        compose.onNodeWithText("Already saved in Rust").assertExists()

        repo.emptied.value++

        compose.awaitGone("Already saved in Rust")
    }

    @Test
    fun the_message_can_change_the_folder_of_the_saved_bookmark_and_nothing_else() {
        val vm = addTheSavedLink()

        compose.onNodeWithText("Change folder").performClick()
        compose.waitForIdle()
        vm.folderSheet.pick(3)
        vm.confirmChoose()

        compose.awaitText("Already saved in Articles")
        assertEquals(saved.copy(folderId = 3), stored(21).copy(synced = true))
        // The folder that the form had is still the one for a new bookmark.
        assertEquals(4L, vm.form.value.folderId)
    }

    /** Picks another folder for the saved bookmark from the message. */
    private fun moveTheSavedBookmark(vm: NewBookmarkViewModel) {
        compose.onNodeWithText("Change folder").performClick()
        compose.waitForIdle()
        vm.folderSheet.pick(3)
        vm.confirmChoose()
        compose.waitForIdle()
    }

    @Test
    fun a_move_of_the_saved_bookmark_that_fails_says_so_and_can_be_tried_again() {
        val vm = addTheSavedLink()
        repo.failMoves = true
        moveTheSavedBookmark(vm)

        compose.awaitText(FolderSheetCopy.moveFailedTitle(FolderSheetCopy.items(1, 0)))
        compose.onNodeWithText(FolderSheetCopy.MOVE_FAILED_BODY).assertExists()
        assertEquals(saved, stored(21))

        repo.failMoves = false
        moveTheSavedBookmark(vm)
        compose.awaitText("Already saved in Articles")
        assertEquals(3L, stored(21).folderId)
    }

    @Test
    fun a_move_of_a_saved_bookmark_that_is_gone_says_so() {
        val vm = addTheSavedLink()
        runBlocking { repo.delete(listOf(21)) }
        moveTheSavedBookmark(vm)

        compose.awaitText("This bookmark is no longer saved. Go back to your bookmarks.")
    }

    @Test
    fun an_edit_to_a_link_that_is_taken_gives_the_true_reason() {
        val vm = open(TasselRoute.EditBookmark(22))
        compose.waitUntil(5_000) { vm.form.value.isEdit }
        vm.addressField.setTextAndPlaceCursorAtEnd("saved.invalid")
        compose.waitForIdle()
        compose.onNodeWithText("Save changes").performClick()

        compose.awaitText("Changes not saved")
        compose.onNodeWithText("This link is already saved as another bookmark, in Rust.").assertExists()
        compose.onAllNodesWithText("storage", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("Try again").assertCountEquals(0)
        assertEquals(listOf(saved, other), listOf(stored(21), stored(22)))
    }

    @Test
    fun an_edit_of_a_bookmark_that_is_gone_gives_the_true_reason() {
        open(TasselRoute.EditBookmark(404))

        compose.awaitText("Changes not saved")
        compose.onNodeWithText("This bookmark is no longer saved. Go back to your bookmarks.").assertExists()
        compose.onAllNodesWithText("Try again").assertCountEquals(0)
    }
}

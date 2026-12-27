package xyz.graphitenerd.tassel

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.screens.folders.FolderEvent
import xyz.graphitenerd.tassel.screens.folders.FolderListUi
import xyz.graphitenerd.tassel.screens.folders.FolderScreenContent
import xyz.graphitenerd.tassel.screens.folders.FolderSelection
import xyz.graphitenerd.tassel.ui.DeleteNotice
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.FolderRowUi
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord
import xyz.graphitenerd.tassel.ui.foldersheet.UndoFallback
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * Folders: where you are (the bar and the path), what the folder holds, its loading, failed and
 * empty states, the selection bar, and the snackbars that can undo a move or a delete.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FolderScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val home = FolderCrumb(1, "Home")
    private val work = FolderCrumb(2, "Work")
    private val reading = FolderCrumb(3, "Reading")

    private val workRow = FolderRowUi(2, "Work", false, "2 bookmarks · 1 folder", true)
    private val untitledRow = FolderRowUi(5, "Untitled folder", true, "No bookmarks", false)

    private val marks = listOf(
        Bookmark(id = 101, rawUrl = "https://a.example", title = "Rust book"),
        Bookmark(id = 102, rawUrl = "https://b.example", title = "Kotlin flows")
    )

    private val homeState = FolderListUi(
        path = listOf(home),
        rows = listOf(untitledRow, workRow),
        bookmarks = marks
    )

    /** Calls the screen made, in order. */
    private val calls = mutableListOf<String>()

    private fun show(
        state: FolderListUi,
        selection: FolderSelection = FolderSelection(),
        lastMove: MoveRecord? = null,
        undoFallback: UndoFallback? = null,
        deleteNotice: DeleteNotice? = null
    ) {
        compose.setContent {
            TasselTheme(darkTheme = false) {
                FolderScreenContent(
                    state = state,
                    selection = selection,
                    lastMove = lastMove,
                    undoFallback = undoFallback,
                    deleteNotice = deleteNotice,
                    onEvent = { calls += "event $it" },
                    onOpenFolder = { calls += "open $it" },
                    onNavigateToFolder = { path, target -> calls += "go $path $target" },
                    onOpenDrawer = { calls += "drawer" },
                    onNewFolder = { calls += "new folder" },
                    onAddBookmark = { calls += "add bookmark $it" },
                    onRetry = { calls += "retry" },
                    onUndoMove = { calls += "undo move ${it.id}" },
                    onMoveSnackbarDone = { calls += "move done" },
                    onUndoDelete = { calls += "undo delete ${it.bookmarks.single().id}" }
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun home_shows_its_title_the_menu_and_no_way_up() {
        show(homeState)

        compose.onNodeWithText("Folders").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Back to", substring = true).assertCountEquals(0)
        compose.onNodeWithContentDescription("Open menu").performClick()

        assertEquals(listOf("drawer"), calls)
    }

    @Test
    fun a_folder_lists_its_subfolders_then_its_bookmarks_under_a_label() {
        show(homeState)

        compose.onNodeWithContentDescription("Work, 2 bookmarks · 1 folder").assertIsDisplayed()
        compose.onNodeWithContentDescription("Untitled folder, No bookmarks").assertIsDisplayed()
        compose.onNodeWithText("Bookmarks in Home · 2").assertIsDisplayed()
        compose.onNodeWithText("Rust book").assertIsDisplayed()

        compose.onNodeWithContentDescription("Work, 2 bookmarks · 1 folder").performClick()
        assertEquals(listOf("open 2"), calls)
    }

    @Test
    fun a_nested_folder_names_itself_and_up_goes_to_its_parent() {
        show(FolderListUi(path = listOf(home, work, reading), bookmarks = marks))

        compose.onNodeWithContentDescription("Back to Work").performClick()

        assertEquals(listOf("go [1, 2, 3] 2"), calls)
        compose.onAllNodesWithText("Reading").fetchSemanticsNodes().let {
            assertTrue("the bar and the path both name Reading", it.size >= 2)
        }
    }

    @Test
    fun a_crumb_goes_to_that_folder() {
        show(FolderListUi(path = listOf(home, work, reading), bookmarks = marks))

        compose.onNodeWithContentDescription("Folder path").assertExists()
        compose.onNodeWithText("Home").performClick()

        assertEquals(listOf("go [1, 2, 3] 1"), calls)
    }

    @Test
    fun loading_shows_placeholder_rows_and_no_empty_state() {
        show(FolderListUi(path = listOf(home, work), loading = true))

        compose.onNodeWithContentDescription("Loading").assertExists()
        compose.onAllNodesWithText("Nothing in Work yet").assertCountEquals(0)
    }

    @Test
    fun a_failed_load_says_so_and_can_try_again() {
        show(FolderListUi(path = listOf(home, work), error = true))

        compose.onNodeWithText("Couldn’t load your folders").assertIsDisplayed()
        compose.onNodeWithText("Your bookmarks on this phone are safe.").assertIsDisplayed()
        compose.onAllNodesWithText("Nothing in Work yet").assertCountEquals(0)
        compose.onNodeWithText("Try again").performClick()

        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun an_empty_folder_offers_a_new_folder_and_a_bookmark() {
        show(FolderListUi(path = listOf(home, work)))

        compose.onNodeWithText("Nothing in Work yet").assertIsDisplayed()
        compose.onNodeWithText("New folder").performClick()
        compose.onNodeWithText("Add bookmark").performClick()

        assertEquals(listOf("new folder", "add bookmark 2"), calls)
    }

    @Test
    fun selection_shows_its_count_and_back_clears_it_first() {
        show(
            homeState,
            FolderSelection(folders = setOf(2L), bookmarks = setOf(101L), isSelectionMode = true)
        )

        compose.onNodeWithText("2 selected").assertIsDisplayed()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(listOf("event ${FolderEvent.ClearSelection}"), calls)
    }

    @Test
    fun a_move_shows_a_snackbar_whose_undo_puts_it_back() {
        val moved = listOf(101L, 102L).map {
            val before = Bookmark(id = it, rawUrl = "https://site.example/$it", folderId = 1)
            BookmarkChange(before, before.copy(folderId = 5))
        }
        val move = MoveRecord(
            id = 7,
            bookmarks = moved,
            folderParents = emptyMap(),
            targetLabel = "Work"
        )
        show(homeState, lastMove = move)

        compose.awaitText("Moved 2 bookmarks to Work")
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { calls.isNotEmpty() }

        assertEquals(listOf("undo move 7"), calls)
    }

    @Test
    fun an_undo_that_fell_back_to_home_says_so() {
        show(homeState, undoFallback = UndoFallback(id = 3, count = 2))

        compose.awaitText("2 bookmarks went to Home: their folder is gone.")
    }

    @Test
    fun deleting_a_bookmark_names_it_and_can_be_undone() {
        show(homeState, deleteNotice = DeleteNotice(Deletion(listOf(marks[0]))))

        compose.awaitText("Deleted “Rust book”")
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { calls.isNotEmpty() }

        assertEquals(listOf("undo delete 101"), calls)
    }
}

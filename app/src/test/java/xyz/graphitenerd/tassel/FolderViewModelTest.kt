package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.folders.FolderEvent
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.SheetError

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class FolderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var repository: FakeRepository
    private lateinit var viewModel: FolderViewModel
    private val sheet get() = viewModel.folderSheet.state.value

    @Before
    fun setUp() {
        repository = FakeRepository(sheetTreeBookmarks(), sheetTreeFolders)
        viewModel = FolderViewModel(repository, repository, mainDispatcherRule.testDispatcher)
    }

    @Test
    fun the_move_sheet_names_folders_as_folders() {
        viewModel.openMoveSheet(emptyList(), "Home", folderIds = setOf(2L))
        assertEquals("Move 1 folder", FolderSheetCopy.title(sheet.mode))
        viewModel.openMoveSheet(listOf(101), "Home", folderIds = setOf(2L, 3L))
        assertEquals("Move 3 items", FolderSheetCopy.title(sheet.mode))
    }

    @Test
    fun moving_from_recents_moves_every_selected_bookmark() {
        var done = false
        viewModel.openMoveSheet(listOf(101, 102, 103), "Recents")
        assertEquals("Move 3 bookmarks", FolderSheetCopy.title(sheet.mode))
        assertEquals("From Recents", FolderSheetCopy.subtitle(sheet.mode, sheet.path))

        viewModel.folderSheet.pick(2)
        assertEquals("Move to Work", FolderSheetCopy.confirmLabel(sheet))
        viewModel.confirmMove(listOf(101, 102, 103), emptyList()) { done = true }

        assertEquals(listOf(2L, 2L, 2L), listOf(101L, 102L, 103L).map { repository.folderOf(it) })
        assertTrue(done)
        assertFalse(sheet.visible)
    }

    @Test
    fun confirming_with_no_folder_picked_does_nothing() {
        var done = false
        viewModel.openMoveSheet(listOf(101), "Recents")
        assertNull(viewModel.folderSheet.confirmTarget())
        assertEquals(FolderSheetCopy.PICK_A_FOLDER, FolderSheetCopy.confirmLabel(sheet))

        viewModel.confirmMove(listOf(101), emptyList()) { done = true }

        assertEquals(1L, repository.folderOf(101))
        assertFalse(done)
        assertTrue(sheet.visible)
    }

    @Test
    fun bookmarks_already_in_the_target_close_the_sheet_without_an_error() {
        var done = false
        viewModel.openMoveSheet(listOf(104, 105), "Work")
        viewModel.folderSheet.pick(2)

        viewModel.confirmMove(listOf(104, 105), emptyList()) { done = true }

        assertEquals(listOf(2L, 2L), listOf(104L, 105L).map { repository.folderOf(it) })
        assertFalse(sheet.visible)
        assertNull(sheet.error)
        assertTrue(done)
    }

    @Test
    fun a_failed_move_keeps_the_sheet_open_with_an_error_and_moves_nothing() {
        viewModel.openMoveSheet(listOf(101, 102, 103), "Recents")
        viewModel.folderSheet.pick(4)
        repository.failMoves = true

        viewModel.confirmMove(listOf(101, 102, 103), emptyList()) {}

        assertTrue(sheet.visible)
        assertEquals(SheetError.MoveFailed, sheet.error)
        assertEquals(
            "Couldn’t move 3 bookmarks",
            FolderSheetCopy.moveFailedTitle((sheet.mode as FolderSheetMode.Move).what)
        )
        assertEquals(listOf(1L, 1L, 1L), listOf(101L, 102L, 103L).map { repository.folderOf(it) })

        repository.failMoves = false
        viewModel.confirmMove(listOf(101, 102, 103), emptyList()) {}

        assertEquals(listOf(4L, 4L, 4L), listOf(101L, 102L, 103L).map { repository.folderOf(it) })
        assertFalse(sheet.visible)
    }

    @Test
    fun the_create_action_makes_a_folder_in_the_folder_on_screen() {
        viewModel.refreshScreen(2)
        viewModel.openCreateSheet()

        assertEquals(FolderSheetMode.Create(standalone = true), sheet.mode)
        assertEquals("New folder", FolderSheetCopy.title(sheet.mode))
        assertEquals("Create in: Home / Work", FolderSheetCopy.subtitle(sheet.mode, sheet.path))
        assertEquals(FolderSheetCopy.CREATE_FOLDER, FolderSheetCopy.confirmLabel(sheet))
        assertNotEquals("Move to folder", FolderSheetCopy.confirmLabel(sheet))

        viewModel.folderSheet.onNameChange("Rust")
        viewModel.folderSheet.submitCreate()

        val rust = repository.foldersNow().single { it.parentId == 2L && it.name == "Rust" }
        assertEquals(2L, rust.parentId)
        assertFalse(sheet.visible)
        assertEquals("Folder created", viewModel.snackbarMessage.value)
    }

    @Test
    fun selected_folders_are_not_offered_as_targets() {
        viewModel.openMoveSheet(emptyList(), "Home", folderIds = setOf(2L))

        assertFalse(sheet.rows.any { it.id == 2L })
        assertTrue(sheet.rows.any { it.id == 4L })
    }

    @Test
    fun moving_folders_changes_their_parent() {
        viewModel.openMoveSheet(emptyList(), "Home", folderIds = setOf(5L))
        viewModel.folderSheet.pick(4)

        viewModel.confirmMove(emptyList(), listOf(5L)) {}

        assertEquals(4L, repository.foldersNow().single { it.id == 5L }.parentId)
    }

    @Test
    fun the_folder_list_shows_a_new_subfolder_without_a_refresh() {
        viewModel.refreshScreen(2)
        assertEquals(listOf(3L), viewModel.listState.value.rows.map { it.id })

        runBlocking { repository.insertFolder(BookmarkFolder(id = 9, name = "Archive", parentId = 2)) }

        assertEquals(listOf("Archive", "Reading"), viewModel.listState.value.rows.map { it.label })
    }

    @Test
    fun the_bookmark_list_follows_moves() = runTest {
        viewModel.refreshScreen(2)
        assertEquals(listOf(104L, 105L), viewModel.listState.value.bookmarks.map { it.id })

        repository.moveBookmarks(listOf(101), 2)

        assertEquals(
            setOf(101L, 104L, 105L),
            viewModel.listState.value.bookmarks.map { it.id }.toSet()
        )
    }

    @Test
    fun deleting_the_folder_on_screen_goes_back_to_its_parent() = runTest {
        viewModel.refreshScreen(3)
        assertEquals(3L, viewModel.currentFolder.value?.id)

        repository.deleteFolderById(3)

        assertEquals(2L, viewModel.currentFolderId)
        assertEquals(2L, viewModel.goneTo.value)
        assertEquals(2L, viewModel.currentFolder.value?.id)
        assertEquals(emptyList<Long>(), viewModel.listState.value.rows.map { it.id })
    }

    @Test
    fun home_lists_its_subfolders_and_bookmarks_with_no_way_up() {
        val state = viewModel.listState.value

        assertFalse(state.loading)
        assertFalse(state.error)
        assertEquals(listOf(FolderCrumb(1, "Home")), state.path)
        assertNull(state.parent)
        assertEquals(
            listOf("Untitled folder", "Programming", "Untitled folder", "Work"),
            state.rows.map { it.label }
        )
        assertEquals(listOf(101L, 102L, 103L), state.bookmarks.map { it.id })
        assertTrue(state.rows.single { it.id == 2L }.hasSubfolders)
    }

    @Test
    fun a_nested_folder_carries_its_path_from_home_and_its_parent() {
        viewModel.refreshScreen(3)
        val state = viewModel.listState.value

        assertEquals(listOf("Home", "Work", "Reading"), state.path.map { it.label })
        assertEquals(FolderCrumb(3, "Reading"), state.here)
        assertEquals(FolderCrumb(2, "Work"), state.parent)
        assertTrue(state.isEmpty)
        assertEquals("Nothing in Reading yet", FolderSheetCopy.foldersEmptyTitle(state.here))
    }

    @Test
    fun a_failed_read_shows_the_error_and_retry_loads_the_folder() {
        repository.failFolderList = true
        viewModel.refreshScreen(2)

        val failed = viewModel.listState.value
        assertTrue(failed.error)
        assertFalse(failed.isEmpty)
        assertTrue(failed.rows.isEmpty())

        repository.failFolderList = false
        viewModel.retry()

        val loaded = viewModel.listState.value
        assertFalse(loaded.error)
        assertEquals(listOf(3L), loaded.rows.map { it.id })
        assertEquals(listOf(104L, 105L), loaded.bookmarks.map { it.id })
        assertEquals("Work", loaded.here.label)
    }

    @Test
    fun the_list_state_follows_a_new_subfolder() {
        viewModel.refreshScreen(2)

        runBlocking { repository.insertFolder(BookmarkFolder(id = 9, name = "Archive", parentId = 2)) }

        assertEquals(listOf("Archive", "Reading"), viewModel.listState.value.rows.map { it.label })
    }

    @Test
    fun a_move_from_folders_can_be_undone() {
        viewModel.openMoveSheet(listOf(101, 102), "Home")
        viewModel.folderSheet.pick(4)
        viewModel.confirmMove(listOf(101, 102), emptyList()) {}

        val record = viewModel.lastMove.value!!
        assertEquals("Moved 2 bookmarks to Programming", FolderSheetCopy.moved(record))
        assertEquals(listOf(4L, 4L), listOf(101L, 102L).map { repository.folderOf(it) })

        viewModel.undoMove(record)

        assertEquals(listOf(1L, 1L), listOf(101L, 102L).map { repository.folderOf(it) })
        assertNull(viewModel.lastMove.value)
    }

    @Test
    fun undoing_a_delete_restores_the_folder_under_its_parent_with_its_bookmarks() {
        // A second Work folder, under Programming, holds bookmark 106; Work (2) holds 104 and 105.
        repository = FakeRepository(
            sheetTreeBookmarks() + Bookmark(id = 106, rawUrl = "https://f.example", folderId = 7),
            sheetTreeFolders + BookmarkFolder(id = 7, name = "Work", parentId = 4)
        )
        viewModel = FolderViewModel(repository, repository, mainDispatcherRule.testDispatcher)
        selectFolder(7)
        viewModel.deleteSelectedItems()
        settle()
        assertTrue(repository.foldersNow().none { it.id == 7L })
        // The restored folder is the one that was not there after the delete; its id may be reused.
        val afterDelete = repository.foldersNow().map { it.id }.toSet()

        viewModel.undoDelete()
        settle()

        val restored = repository.foldersNow().single { it.id !in afterDelete }
        assertEquals("Work", restored.name)
        assertEquals(4L, restored.parentId)
        assertEquals(restored.id, repository.folderOf(106))
        assertEquals(listOf(2L, 2L), listOf(104L, 105L).map { repository.folderOf(it) })
        assertEquals(
            BookmarkFolder(id = 2, name = "Work", parentId = 1),
            repository.foldersNow().single { it.id == 2L }
        )
        assertTrue(viewModel.deletedFolders.value.isEmpty())
    }

    @Test
    fun deleting_a_folder_moves_its_bookmarks_and_subfolders_up_and_undo_puts_them_back() {
        // Work (2) holds bookmarks 104 and 105 and the subfolder Reading (3).
        selectFolder(2)
        viewModel.deleteSelectedItems()
        settle()
        assertTrue(repository.foldersNow().none { it.id == 2L })
        assertEquals(1L, repository.foldersNow().single { it.id == 3L }.parentId)
        assertEquals(listOf(1L, 1L), listOf(104L, 105L).map { repository.folderOf(it) })
        val afterDelete = repository.foldersNow().map { it.id }.toSet()

        viewModel.undoDelete()
        settle()

        val restored = repository.foldersNow().single { it.id !in afterDelete }
        assertEquals("Work", restored.name)
        assertEquals(restored.id, repository.foldersNow().single { it.id == 3L }.parentId)
        assertEquals(listOf(restored.id, restored.id), listOf(104L, 105L).map { repository.folderOf(it) })
    }

    @Test
    fun undoing_the_delete_of_an_empty_folder_changes_no_other_folder() {
        val others = repository.foldersNow().filterNot { it.id == 3L }
        val placement = sheetTreeBookmarks().associate { it.id to it.folderId }

        selectFolder(3)
        viewModel.deleteSelectedItems()
        settle()
        assertTrue(repository.foldersNow().none { it.name == "Reading" })
        val afterDelete = repository.foldersNow().map { it.id }.toSet()

        viewModel.undoDelete()
        settle()

        val restored = repository.foldersNow().single { it.id !in afterDelete }
        assertEquals("Reading", restored.name)
        assertEquals(2L, restored.parentId)
        assertEquals(others, repository.foldersNow().filterNot { it.id == restored.id })
        assertEquals(placement, placement.keys.associateWith { repository.folderOf(it) })
    }

    /** Selects folder [id] the way the Folders screen does, and waits for the selection. */
    private fun selectFolder(id: Long) {
        settle()
        viewModel.onEvent(FolderEvent.Select(listOf(id), emptyList()))
        val selection = awaitState(viewModel.selection) { it.folders == listOf(id) }
        assertEquals(setOf(id), selection.folders)
    }

    private fun settle() {
        repeat(3) {
            Snapshot.sendApplyNotifications()
            mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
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

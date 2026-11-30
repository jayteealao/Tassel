package xyz.graphitenerd.tassel

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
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
        assertEquals("Couldn’t move 3 bookmarks", FolderSheetCopy.moveFailedTitle(3))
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
        assertEquals(listOf(3L), viewModel.folders.value.map { it.id })

        viewModel.insertFolder(BookmarkFolder(id = 9, name = "Archive", parentId = 2))

        assertEquals(listOf("Archive", "Reading"), viewModel.folders.value.map { it.name })
    }

    @Test
    fun the_bookmark_list_follows_moves() = runTest {
        viewModel.refreshScreen(2)
        assertEquals(listOf(104L, 105L), viewModel.bookmarks.value.map { it.id })

        repository.moveBookmarks(listOf(101), 2)

        assertEquals(setOf(101L, 104L, 105L), viewModel.bookmarks.value.map { it.id }.toSet())
    }

    @Test
    fun deleting_the_folder_on_screen_goes_back_to_its_parent() = runTest {
        viewModel.refreshScreen(3)
        assertEquals(3L, viewModel.currentFolder.value?.id)

        repository.deleteFolderById(3)

        assertEquals(2L, viewModel.currentFolderId)
        assertEquals(2L, viewModel.currentFolder.value?.id)
        assertEquals(emptyList<Long>(), viewModel.folders.value.map { it.id })
    }
}

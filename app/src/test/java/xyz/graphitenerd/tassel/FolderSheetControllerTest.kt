package xyz.graphitenerd.tassel

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.SheetError

/** A folder tree Home / Work / Reading, plus Programming and two folders with no real name. */
val sheetTreeFolders = listOf(
    BookmarkFolder(id = 1, name = "home", parentId = null),
    BookmarkFolder(id = 2, name = "Work", parentId = 1),
    BookmarkFolder(id = 3, name = "Reading", parentId = 2),
    BookmarkFolder(id = 4, name = "Programming", parentId = 1),
    BookmarkFolder(id = 5, name = "undefined", parentId = 1),
    BookmarkFolder(id = 6, name = " ", parentId = 1)
)

fun sheetTreeBookmarks() = listOf(
    Bookmark(id = 101, rawUrl = "https://a.example", folderId = 1),
    Bookmark(id = 102, rawUrl = "https://b.example", folderId = 1),
    Bookmark(id = 103, rawUrl = "https://c.example", folderId = 1),
    Bookmark(id = 104, rawUrl = "https://d.example", folderId = 2),
    Bookmark(id = 105, rawUrl = "https://e.example", folderId = 2)
)

@OptIn(ExperimentalCoroutinesApi::class)
class FolderSheetControllerTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeRepository(sheetTreeBookmarks(), sheetTreeFolders)
    private val controller = FolderSheetController(repository, TestScope(dispatcher), dispatcher)
    private val state get() = controller.state.value

    @Test
    fun opening_in_a_folder_lists_its_subfolders_with_counts() {
        controller.open(FolderSheetMode.Move(3, "Recents"), 1)

        assertTrue(state.visible)
        assertEquals(listOf(FolderCrumb(1, "Home")), state.path)
        assertEquals(
            listOf("Untitled folder", "Programming", "Untitled folder", "Work"),
            state.rows.map { it.label }
        )
        val work = state.rows.single { it.id == 2L }
        assertEquals("2 bookmarks · 1 folder", work.countLine)
        assertTrue(work.hasSubfolders)
        val programming = state.rows.single { it.id == 4L }
        assertEquals("Empty", programming.countLine)
        assertFalse(programming.hasSubfolders)
        assertTrue(state.rows.single { it.id == 5L }.untitled)
        assertEquals("Move 3 bookmarks", FolderSheetCopy.title(state.mode))
        assertEquals("From Recents", FolderSheetCopy.subtitle(state.mode, state.path))
    }

    @Test
    fun browsing_in_and_back_up_by_crumb() {
        controller.open(FolderSheetMode.Choose("Home"), 1)

        controller.browse(2)
        assertEquals(listOf("Home", "Work"), state.path.map { it.label })
        assertEquals(listOf("Reading"), state.rows.map { it.label })

        controller.browse(state.path.first().id)
        assertEquals(listOf("Home"), state.path.map { it.label })
    }

    @Test
    fun picking_a_row_twice_clears_the_pick() {
        controller.open(FolderSheetMode.Move(1, "Recents"), 1)

        controller.pick(4)
        assertEquals(4L, state.pickedId)
        controller.pick(4)
        assertNull(state.pickedId)
    }

    @Test
    fun confirm_targets_the_pick_else_a_folder_with_no_subfolders_else_nothing() {
        controller.open(FolderSheetMode.Move(2, "Recents"), 1)
        assertNull(controller.confirmTarget())
        assertEquals("Pick a folder", FolderSheetCopy.confirmLabel(state))

        controller.pick(4)
        assertEquals("Move to Programming", FolderSheetCopy.confirmLabel(state))

        controller.browse(3)
        assertEquals(FolderCrumb(3, "Reading"), controller.confirmTarget())
        assertEquals("Move to Reading", FolderSheetCopy.confirmLabel(state))

        controller.open(FolderSheetMode.Choose("Reading"), 3)
        assertEquals("Save in Reading", FolderSheetCopy.confirmLabel(state))
    }

    @Test
    fun a_blank_name_is_refused_and_nothing_is_created() {
        controller.open(FolderSheetMode.Choose("Home"), 1)
        controller.startCreate()
        controller.onNameChange("   ")
        controller.submitCreate()

        assertEquals("Name the folder.", state.create?.error)
        assertEquals(sheetTreeFolders.size, repository.foldersNow().size)
    }

    @Test
    fun a_name_a_sibling_already_has_is_refused_ignoring_case_and_spaces() {
        controller.open(FolderSheetMode.Choose("Home"), 1)
        controller.startCreate()
        controller.onNameChange(" work ")
        controller.submitCreate()

        assertEquals(
            "Home already has a folder named work. Pick another name.",
            state.create?.error
        )
        assertEquals(sheetTreeFolders.size, repository.foldersNow().size)
    }

    @Test
    fun creating_in_a_browsed_subfolder_creates_there_and_comes_back_picked() =
        runTest(dispatcher) {
            val created = mutableListOf<BookmarkFolder>()
            backgroundScope.launch { controller.created.collect { created += it } }
            controller.open(FolderSheetMode.Choose("Home"), 1)
            controller.browse(2)

            controller.startCreate()
            assertEquals("New folder", FolderSheetCopy.title(state.mode))
            assertEquals("Create in: Home / Work", FolderSheetCopy.subtitle(state.mode, state.path))
            controller.onNameChange("Later")
            controller.submitCreate()

            val later = repository.foldersNow().single { it.name == "Later" }
            assertEquals(2L, later.parentId)
            assertEquals(listOf(later), created)
            assertTrue(state.mode is FolderSheetMode.Choose)
            assertEquals(2L, state.folderId)
            assertEquals(later.id, state.pickedId)
            assertNull(state.create)
            assertEquals("Save in Later", FolderSheetCopy.confirmLabel(state))
        }

    @Test
    fun cancelling_create_returns_to_the_earlier_mode() {
        controller.open(FolderSheetMode.Move(2, "Recents"), 1)
        controller.startCreate()
        controller.cancelCreate()

        assertTrue(state.mode is FolderSheetMode.Move)
        assertTrue(state.visible)
        assertNull(state.create)
    }

    @Test
    fun a_sheet_opened_only_to_create_closes_after_creating() {
        controller.open(FolderSheetMode.Create(standalone = true), 2)
        assertEquals("Create in: Home / Work", FolderSheetCopy.subtitle(state.mode, state.path))
        assertEquals("Create folder", FolderSheetCopy.confirmLabel(state))

        controller.onNameChange("Ideas")
        controller.submitCreate()

        assertFalse(state.visible)
        assertEquals(2L, repository.foldersNow().single { it.name == "Ideas" }.parentId)
    }

    @Test
    fun folders_being_moved_are_not_offered_as_targets() {
        controller.open(FolderSheetMode.Move(1, "Home", excludedFolderIds = setOf(2)), 1)

        assertFalse(state.rows.any { it.id == 2L })
    }

    @Test
    fun a_folder_that_no_longer_exists_falls_back_to_home() {
        controller.open(FolderSheetMode.Choose("Home"), 99)

        assertEquals(1L, state.folderId)
        assertEquals(listOf("Home"), state.path.map { it.label })
    }

    @Test
    fun one_bookmark_reads_singular_and_errors_clear() {
        controller.open(FolderSheetMode.Move(1, "Work"), 1)
        assertEquals("Move 1 bookmark", FolderSheetCopy.title(state.mode))

        controller.showError(SheetError.MoveFailed)
        assertEquals(SheetError.MoveFailed, state.error)
        controller.clearError()
        assertNull(state.error)
    }

    @Test
    fun names_read_home_and_untitled_folder() {
        assertEquals("Home", FolderSheetCopy.displayName(1, "home"))
        assertEquals("Untitled folder", FolderSheetCopy.displayName(7, ""))
        assertEquals("Untitled folder", FolderSheetCopy.displayName(7, "undefined"))
        assertEquals("Rust", FolderSheetCopy.displayName(7, "Rust"))
    }

    @Test
    fun a_folder_added_under_the_shown_folder_appears_without_browsing_again() = runTest {
        controller.open(FolderSheetMode.Choose("Home"), 2)
        assertEquals(listOf(3L), state.rows.map { it.id })

        repository.insertFolder(BookmarkFolder(id = 7, name = "Archive", parentId = 2))

        assertEquals(listOf("Archive", "Reading"), state.rows.map { it.label })
        assertEquals(2L, state.folderId)
    }

    @Test
    fun deleting_the_shown_folder_moves_the_sheet_to_the_crumb_before_it() = runTest {
        controller.open(FolderSheetMode.Choose("Home"), 1)
        controller.browse(2)
        controller.browse(3)
        assertEquals(listOf("Home", "Work", "Reading"), state.path.map { it.label })

        repository.deleteFolderById(3)

        assertEquals(2L, state.folderId)
        assertEquals(listOf("Home", "Work"), state.path.map { it.label })
        assertEquals(emptyList<Long>(), state.rows.map { it.id })
        assertFalse(state.loading)
    }

    @Test
    fun deleting_the_shown_folder_and_its_parent_falls_back_to_home() = runTest {
        controller.open(FolderSheetMode.Choose("Home"), 1)
        controller.browse(2)
        controller.browse(3)

        repository.deleteFolderById(2)
        repository.deleteFolderById(3)

        assertEquals(1L, state.folderId)
        assertEquals(listOf("Home"), state.path.map { it.label })
        assertEquals(listOf(6L, 4L, 5L), state.rows.map { it.id })
    }

    @Test
    fun a_pick_that_is_deleted_is_cleared() = runTest {
        controller.open(FolderSheetMode.Choose("Home"), 1)
        controller.pick(4)

        repository.deleteFolderById(4)

        assertNull(state.pickedId)
    }

    @Test
    fun rows_are_built_on_the_background_dispatcher() {
        val scheduler = TestCoroutineScheduler()
        val background = StandardTestDispatcher(scheduler)
        val sheet = FolderSheetController(
            repository,
            TestScope(UnconfinedTestDispatcher(scheduler)),
            background
        )

        sheet.open(FolderSheetMode.Choose("Home"), 1)
        assertNull(sheet.state.value.error)
        assertTrue(sheet.state.value.loading)
        assertTrue(sheet.state.value.rows.isEmpty())

        background.scheduler.advanceUntilIdle()

        assertFalse(sheet.state.value.loading)
        assertEquals(4, sheet.state.value.rows.size)
    }
}

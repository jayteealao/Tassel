package xyz.graphitenerd.tassel

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.ui.foldersheet.FolderMoveController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.SheetError

/** Home, Work and Reading inside Work, and an empty Archive: the folders of the move tests. */
private val undoFolders = listOf(
    BookmarkFolder(id = 1, name = "home", parentId = null),
    BookmarkFolder(id = 5, name = "Work", parentId = 1),
    BookmarkFolder(id = 7, name = "Reading", parentId = 5),
    BookmarkFolder(id = 9, name = "Archive", parentId = 1)
)

/** One bookmark filed in Work and one in Reading. */
private fun undoBookmarks() = listOf(
    Bookmark(id = 101, rawUrl = "https://work.example", folderId = 5),
    Bookmark(id = 102, rawUrl = "https://reading.example", folderId = 7)
)

/**
 * A move remembers where each item was, and Undo puts it back; a folder deleted in between sends
 * its bookmarks to Home and says so. The sheet confirms only a folder that is picked, so the moves
 * here go to Archive, a folder of Home with no subfolders.
 */
@RunWith(AndroidJUnit4::class)
class FolderMoveUndoTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dispatcher get() = mainDispatcherRule.testDispatcher
    private val repository = FakeRepository(undoBookmarks(), undoFolders)
    private val mover by lazy {
        FolderMoveController(repository, repository, TestScope(dispatcher), dispatcher)
    }
    private val sheet get() = mover.sheet

    private fun moveToArchive(bookmarkIds: List<Long>, folderIds: List<Long> = emptyList()) {
        mover.open(bookmarkIds, "Recents", folderIds.toSet())
        sheet.pick(9)
        mover.confirm(bookmarkIds, folderIds) {}
    }

    @Test
    fun picking_the_sheets_own_folder_moves_to_home_and_undo_puts_each_back() {
        mover.open(listOf(101, 102), "Recents")
        assertNull(sheet.state.value.confirmTarget)

        sheet.pick(HOME_FOLDER_ID)
        assertEquals("Move to Home", FolderSheetCopy.confirmLabel(sheet.state.value))
        mover.confirm(listOf(101, 102), emptyList()) {}

        assertEquals(listOf(1L, 1L), listOf(101L, 102L).map { repository.folderOf(it) })
        val record = mover.lastMove.value!!
        assertEquals("Moved 2 bookmarks to Home", FolderSheetCopy.moved(record))

        mover.undo(record)

        assertEquals(5L, repository.folderOf(101))
        assertEquals(7L, repository.folderOf(102))
    }

    @Test
    fun undo_puts_each_bookmark_back_in_its_own_folder() {
        moveToArchive(listOf(101, 102))
        val record = mover.lastMove.value!!

        mover.undo(record)

        assertEquals(5L, repository.folderOf(101))
        assertEquals(7L, repository.folderOf(102))
        assertNull(mover.lastMove.value)
        assertNull(mover.undoFallback.value)
    }

    @Test
    fun undo_to_a_deleted_folder_sends_its_bookmarks_home_and_says_so() {
        moveToArchive(listOf(101, 102))
        val record = mover.lastMove.value!!
        kotlinx.coroutines.runBlocking { repository.deleteFolderById(7) }

        mover.undo(record)

        assertEquals(5L, repository.folderOf(101))
        assertEquals(1L, repository.folderOf(102))
        val fallback = mover.undoFallback.value
        assertEquals(1, fallback?.count)
        assertEquals(
            "1 bookmark went to Home: its folder is gone.",
            FolderSheetCopy.undoFellBack(fallback!!.count)
        )
    }

    @Test
    fun moving_a_bookmark_into_its_own_folder_records_nothing() {
        mover.open(listOf(101), "Recents")
        sheet.pick(5)
        var done = false

        mover.confirm(listOf(101), emptyList()) { done = true }

        assertTrue(done)
        assertEquals(5L, repository.folderOf(101))
        assertNull(mover.lastMove.value)
    }

    @Test
    fun undo_of_a_folder_move_gives_the_folder_its_parent_back() {
        moveToArchive(emptyList(), listOf(7))
        assertEquals(9L, repository.foldersNow().single { it.id == 7L }.parentId)
        val record = mover.lastMove.value!!
        assertEquals(mapOf(7L to 5L), record.folderParents)
        assertEquals("Moved 1 folder to Archive", FolderSheetCopy.moved(record))

        mover.undo(record)

        assertEquals(5L, repository.foldersNow().single { it.id == 7L }.parentId)
    }

    @Test
    fun a_failed_move_records_nothing_and_the_sheet_shows_the_error() {
        repository.failMoves = true

        moveToArchive(listOf(101, 102))

        assertNull(mover.lastMove.value)
        assertTrue(sheet.state.value.visible)
        assertEquals(SheetError.MoveFailed, sheet.state.value.error)
        assertEquals(listOf(5L, 7L), listOf(101L, 102L).map { repository.folderOf(it) })
    }

    /** [repository], whose phone is emptied for another account at the end of a move or an undo. */
    private val emptiedMeanwhile = object : IBookmarkRepository by repository {
        override suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int =
            repository.moveBookmarks(ids, folderId).also { repository.emptied.value++ }

        override suspend fun undoChanges(changes: List<BookmarkChange>) {
            repository.undoChanges(changes)
            repository.emptied.value++
        }
    }

    @Test
    fun a_move_during_which_the_phone_is_emptied_gives_no_message() {
        val mover = FolderMoveController(
            emptiedMeanwhile,
            repository,
            TestScope(dispatcher),
            dispatcher
        )
        mover.open(listOf(101), "Recents")
        mover.sheet.pick(9)

        mover.confirm(listOf(101), emptyList()) {}

        assertEquals(1, repository.emptied.value)
        assertNull(mover.lastMove.value)
    }

    @Test
    fun an_undo_during_which_the_phone_is_emptied_does_not_say_that_a_folder_is_gone() {
        // Its first move empties nothing.
        val bookmarks = object : IBookmarkRepository by emptiedMeanwhile {
            override suspend fun moveBookmarks(ids: List<Long>, folderId: Long): Int =
                repository.moveBookmarks(ids, folderId)
        }
        val mover = FolderMoveController(bookmarks, repository, TestScope(dispatcher), dispatcher)
        mover.open(listOf(102), "Recents")
        mover.sheet.pick(9)
        mover.confirm(listOf(102), emptyList()) {}
        kotlinx.coroutines.runBlocking { repository.deleteFolderById(7) }

        mover.undo(mover.lastMove.value!!)

        assertEquals(1, repository.emptied.value)
        assertNull(mover.undoFallback.value)
    }

    @Test
    fun recents_shows_the_move_then_undo_puts_each_bookmark_back() {
        val vm = bookmarkViewModel(repository, dispatcher)
        vm.onEvent(RecentsEvent.SelectIds(listOf(101, 102)))
        dispatcher.awaitState(vm.recentScreenState) { it.selectedBookmarks == setOf(101L, 102L) }

        vm.openMoveSheet(listOf(101, 102))
        vm.folderSheet.pick(9)
        vm.confirmMove(listOf(101, 102))

        val moved = dispatcher.awaitState(vm.recentScreenState) {
            it.lastMove != null && it.selectedBookmarks.isEmpty()
        }
        assertEquals("Moved 2 bookmarks to Archive", FolderSheetCopy.moved(moved.lastMove!!))
        assertFalse(moved.isSelectionMode)
        assertEquals(listOf(9L, 9L), listOf(101L, 102L).map { repository.folderOf(it) })

        vm.undoMove(moved.lastMove)

        assertEquals(5L, repository.folderOf(101))
        assertEquals(7L, repository.folderOf(102))
        assertNull(dispatcher.awaitState(vm.recentScreenState) { it.lastMove == null }.lastMove)
    }
}

package xyz.graphitenerd.tassel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.ui.DeleteController
import xyz.graphitenerd.tassel.ui.components.DELETE_FAILED
import xyz.graphitenerd.tassel.ui.components.UNDO_FAILED
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * An Undo belongs to one deletion: once its snackbar has closed, a later delete offers only its
 * own bookmarks, so Undo never brings back something the person already dealt with.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeleteUndoOnceTest {

    @get:Rule
    val compose = createComposeRule()

    private val repo = FakeRepository(rustBookmarks, rustFolders)
    private val dispatcher = UnconfinedTestDispatcher()
    private val first = rustBookmarks[0]
    private val second = rustBookmarks[1]

    private val rows = MutableStateFlow(PagingData.from(rustBookmarks, allLoaded))

    @Test
    fun aFailedDeleteAndAFailedUndoSaySo() {
        val vm = bookmarkViewModel(repo, dispatcher)
        compose.setContent {
            TasselTheme(darkTheme = false) {
                RecentScreen(
                    bookmarks = rows.collectAsLazyPagingItems(),
                    recentScreenState = vm.recentScreenState.value,
                    onUndoDelete = vm::undoDelete,
                    onDeleteSnackbarDone = vm::deleteSnackbarDone
                )
            }
        }
        repo.failDeletes = true
        vm.deleteBookmark(listOf(first.id))
        compose.awaitText(DELETE_FAILED)

        repo.failDeletes = false
        vm.deleteBookmark(listOf(first.id))
        compose.awaitText("Deleted “${first.title}”")
        repo.failDeletes = true
        compose.onNodeWithText("Undo").performClick()
        compose.awaitText(UNDO_FAILED)
        assertTrue("the Undo is still open", repo.stands.isEmpty())

        repo.failDeletes = false
        compose.onNodeWithText("Try again").performClick()
        compose.awaitGone(UNDO_FAILED)

        val stored = runBlocking { repo.getAllBookmarks().first() }
        assertEquals(1, stored.count { it.id == first.id })
        assertTrue(repo.stands.isEmpty())
    }

    @Test
    fun whenThePhoneIsEmptiedTheMessageOnScreenAndTheOneBehindItGo() {
        val vm = bookmarkViewModel(repo, dispatcher)
        compose.setContent {
            TasselTheme(darkTheme = false) {
                RecentScreen(
                    bookmarks = rows.collectAsLazyPagingItems(),
                    recentScreenState = vm.recentScreenState.value,
                    onUndoMove = vm::undoMove,
                    onMoveSnackbarDone = vm::moveSnackbarDone,
                    onUndoDelete = vm::undoDelete,
                    onDeleteSnackbarDone = vm::deleteSnackbarDone
                )
            }
        }
        val folder = rustFolders.first { it.parentId == HOME_FOLDER_ID && it.id != first.folderId }
        vm.openMoveSheet(listOf(first.id))
        vm.folderSheet.pick(folder.id)
        vm.confirmMove(listOf(first.id))
        compose.awaitText("Moved 1 bookmark to ${folder.name}")
        vm.deleteBookmark(listOf(second.id))
        compose.waitUntil(5_000) {
            compose.waitForIdle()
            vm.recentScreenState.value.deleteNotice != null
        }
        compose.onAllNodesWithText("Undo").assertCountEquals(1)

        repo.emptied.value++

        compose.awaitGone("Moved 1 bookmark to ${folder.name}")
        // Now the one behind it would have its turn.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertNull(vm.recentScreenState.value.deleteNotice)
        compose.onAllNodesWithText("Undo").assertCountEquals(0)
        compose.onAllNodesWithText("Deleted “${second.title}”").assertCountEquals(0)
    }

    @Test
    fun aDeleteOrAnUndoDuringWhichThePhoneIsEmptiedGivesNoMessage() {
        var emptiesOnDelete = false
        val bookmarks = object : IBookmarkRepository by repo {
            override suspend fun delete(bookmarkIds: List<Long>, folderIds: List<Long>) =
                repo.delete(bookmarkIds, folderIds).also {
                    if (emptiesOnDelete) repo.emptied.value++
                }

            override fun undoDelete(deletion: Deletion, onFailed: () -> Unit) {
                repo.emptied.value++
                onFailed()
            }
        }
        val deletes = DeleteController(bookmarks, CoroutineScope(dispatcher), dispatcher)

        deletes.delete(listOf(first.id))
        deletes.undo(deletes.notice.value!!.deletion!!)
        assertNull(deletes.notice.value)
        emptiesOnDelete = true
        deletes.delete(listOf(second.id))
        assertNull(deletes.notice.value)
    }

    @Test
    fun aSecondDeleteOffersToUndoOnlyItself() {
        val vm = bookmarkViewModel(repo, dispatcher)
        var onRecents by mutableStateOf(true)
        compose.setContent {
            TasselTheme(darkTheme = false) {
                // Wired as the app wires Recents.
                if (onRecents) {
                    RecentScreen(
                        bookmarks = rows.collectAsLazyPagingItems(),
                        recentScreenState = vm.recentScreenState.value,
                        onDeleteBookmarks = vm::deleteBookmark,
                        onUndoDelete = vm::undoDelete,
                        onDeleteSnackbarDone = vm::deleteSnackbarDone
                    )
                }
            }
        }

        vm.deleteBookmark(listOf(first.id))
        compose.awaitText("Deleted “${first.title}”")
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()

        // Another screen and back: the delete that was undone is not offered again.
        onRecents = false
        compose.awaitGone("Recents")
        onRecents = true
        compose.awaitText("Recents")
        compose.waitForIdle()
        compose.onAllNodesWithText("Deleted “${first.title}”").assertCountEquals(0)

        vm.deleteBookmark(listOf(second.id))
        compose.awaitText("Deleted “${second.title}”")
        compose.onAllNodesWithText("Deleted 2 bookmarks").assertCountEquals(0)
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()

        val stored = runBlocking { repo.getAllBookmarks().first() }
        assertEquals(1, stored.count { it.id == first.id })
        assertEquals(1, stored.count { it.id == second.id })
    }
}

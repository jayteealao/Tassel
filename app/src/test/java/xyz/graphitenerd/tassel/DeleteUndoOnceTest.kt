package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * An Undo belongs to one deletion: once its snackbar has closed, a later delete offers only its
 * own bookmarks, so Undo never brings back something the person already dealt with.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class DeleteUndoOnceTest {

    @get:Rule
    val compose = createComposeRule()

    private val repo = FakeRepository(rustBookmarks, rustFolders)
    private val dispatcher = UnconfinedTestDispatcher()
    private val first = rustBookmarks[0]
    private val second = rustBookmarks[1]

    private val loaded = LoadStates(
        refresh = LoadState.NotLoading(true),
        prepend = LoadState.NotLoading(true),
        append = LoadState.NotLoading(true)
    )
    private val rows = MutableStateFlow(PagingData.from(rustBookmarks, loaded))

    @Test
    fun aSecondDeleteOffersToUndoOnlyItself() {
        val vm = BookmarkViewModel(
            repo,
            repo,
            mock(StorageServiceImpl::class.java),
            mock(AccountServiceImpl::class.java),
            SavedStateHandle(),
            dispatcher
        )
        compose.setContent {
            TasselTheme(darkTheme = false) {
                // Wired as the app wires Recents.
                RecentScreen(
                    bookmarks = rows.collectAsLazyPagingItems(),
                    recentScreenState = vm.recentScreenState.value,
                    onDeleteBookmarks = vm::deleteBookmark,
                    onUndoDelete = vm::addBookmarks,
                    onDeleteSnackbarDone = vm::deleteSnackbarDone
                )
            }
        }

        vm.deleteBookmark(listOf(first.id))
        awaitText("Deleted “${first.title}”")
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()

        vm.deleteBookmark(listOf(second.id))
        awaitText("Deleted “${second.title}”")
        compose.onAllNodesWithText("Deleted 2 bookmarks").assertCountEquals(0)
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()

        val stored = runBlocking { repo.getAllBookmarks().first() }
        assertEquals(1, stored.count { it.id == first.id })
        assertEquals(1, stored.count { it.id == second.id })
    }

    private fun awaitText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}

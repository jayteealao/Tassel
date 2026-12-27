package xyz.graphitenerd.tassel

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionScreen
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionViewModel
import xyz.graphitenerd.tassel.screens.folders.FolderScreen
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.screens.recents.SearchResult
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The screens that list bookmarks. */
enum class RowScreen { Recents, Search, Folder, Collection }

/**
 * A bookmark row on each screen that lists bookmarks, over that screen's own ViewModel: what a
 * swipe, a tap and a long press do. The row is the same everywhere but for one thing, a long press
 * while selecting.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BookmarkRowScreensTest(private val screen: RowScreen) {

    @get:Rule
    val compose = createComposeRule()

    private val first = rustBookmarks[0]
    private val second = rustBookmarks[1]
    private val repo = FakeRepository(rustBookmarks, rustFolders)
    private val dispatcher = UnconfinedTestDispatcher()
    private val edited = mutableListOf<Long>()

    // Fixed rows as a state flow, which show on the first frame; only a folder reads its own list.
    private val rows = MutableStateFlow(PagingData.from(listOf(first, second), allLoaded))

    /** The screen under test, wired as the app wires it. */
    @Composable
    private fun Screen() = when (screen) {
        RowScreen.Recents -> RecentsOrSearch(SearchScreenState())

        RowScreen.Search -> RecentsOrSearch(
            SearchScreenState(
                showSearchResults = true,
                results = listOf(first, second).map { SearchResult(it, "Rust") }
            )
        )

        RowScreen.Folder -> FolderScreen(
            VM = remember {
                FolderViewModel(repo, repo, dispatcher, SavedStateHandle(), first.folderId!!)
            },
            onEditBookmark = { edited += it }
        )

        RowScreen.Collection -> {
            val vm = remember {
                SmartCollectionViewModel(
                    repo,
                    repo,
                    dispatcher,
                    SavedStateHandle(),
                    SmartCollection.ReadLater.id
                )
            }
            SmartCollectionScreen(
                collection = SmartCollection.ReadLater,
                bookmarks = rows.collectAsLazyPagingItems(),
                state = vm.uiState.value,
                onEvent = vm::onEvent,
                onBackClick = {},
                deleteAction = vm::deleteBookmark,
                onUndoDelete = vm::undoDelete,
                onDeleteSnackbarDone = vm::deleteSnackbarDone,
                onBookmarkOpen = vm::trackBookmarkOpen,
                onEditBookmark = { edited += it }
            )
        }
    }

    @Composable
    private fun RecentsOrSearch(search: SearchScreenState) {
        val vm = remember { bookmarkViewModel(repo, dispatcher) }
        RecentScreen(
            bookmarks = rows.collectAsLazyPagingItems(),
            recentScreenState = vm.recentScreenState.value,
            searchScreenState = search,
            onEvent = vm::onEvent,
            onDeleteBookmarks = vm::deleteBookmark,
            onUndoDelete = vm::addBookmarks,
            onDeleteSnackbarDone = vm::deleteSnackbarDone,
            onBookmarkOpen = vm::trackBookmarkOpen,
            onEditBookmark = { edited += it }
        )
    }

    private fun show() {
        compose.setContent { TasselTheme(darkTheme = false) { Screen() } }
        compose.awaitText(first.title!!)
    }

    private fun row(bookmark: Bookmark) = compose.onNodeWithText(bookmark.title!!)

    private fun longPress(bookmark: Bookmark) {
        row(bookmark).performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun stored() = runBlocking { repo.getAllBookmarks().first() }

    private fun actions() = row(first).fetchSemanticsNode().config
        .getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    /** Waits until exactly [expected] are selected; none also means that the selection bar is gone. */
    private fun awaitSelected(vararg expected: Bookmark) {
        val bar = if (expected.isEmpty()) emptyList() else listOf("${expected.size} selected")
        compose.waitUntil(timeoutMillis = 5_000) {
            texts(isSelected()).containsAll(expected.map { it.title }) &&
                texts(hasText(" selected", substring = true)) == bar
        }
    }

    private fun texts(matcher: SemanticsMatcher) = compose.onAllNodes(matcher)
        .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].first().text }

    @Test
    fun aSwipeRightEditsThatBookmark() {
        show()
        assertEquals(listOf("Edit", "Delete"), actions())

        compose.slowSwipe(row(second), 0.85f)

        assertEquals(listOf(second.id), edited)
        assertEquals(rustBookmarks, stored())
    }

    @Test
    fun aSwipeLeftDeletesThatBookmarkAndUndoBringsItBack() {
        show()

        compose.slowSwipe(row(second), -0.85f)
        compose.awaitText("Deleted “${second.title}”")
        compose.waitUntil(timeoutMillis = 5_000) { second !in stored() }
        assertEquals(rustBookmarks - second, stored())

        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { second in stored() }
        compose.awaitGone("Deleted “${second.title}”")
        assertEquals(rustBookmarks.toSet(), stored().toSet())
        assertTrue(edited.isEmpty())
    }

    @Test
    fun aTapOpensTheLinkAndCountsTheOpen() {
        show()

        row(second).performClick()
        compose.waitForIdle()

        val intent = shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(second.rawUrl, intent.dataString)
        assertEquals(listOf(second.id), stored().filter { it.openCount == 1 }.map { it.id })
    }

    @Test
    fun aLongPressStartsTheSelectionAndWhileSelectingDoesWhatThisScreenDoes() {
        show()

        longPress(first)
        awaitSelected(first)
        assertEquals(emptyList<String>(), actions())

        longPress(second)
        when (screen) {
            RowScreen.Recents, RowScreen.Search -> awaitSelected(first)
            RowScreen.Folder, RowScreen.Collection -> awaitSelected(first, second)
        }

        // On a selected row: a folder takes it out of the selection, the others leave it in.
        longPress(first)
        when (screen) {
            RowScreen.Recents, RowScreen.Search -> awaitSelected(first)
            RowScreen.Folder -> awaitSelected(second)
            RowScreen.Collection -> awaitSelected(first, second)
        }

        // A tap toggles the row everywhere, and takes no link with it.
        row(second).performClick()
        when (screen) {
            RowScreen.Recents, RowScreen.Search -> awaitSelected(first, second)
            RowScreen.Folder -> awaitSelected()
            RowScreen.Collection -> awaitSelected(first)
        }
        assertTrue(stored().all { it.openCount == 0 })
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens() = RowScreen.entries
    }
}

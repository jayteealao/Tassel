package xyz.graphitenerd.tassel

import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.lifecycle.SavedStateHandle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.screens.recents.RecentScreenState
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.screens.recents.SEARCH_DEBOUNCE_MS
import xyz.graphitenerd.tassel.screens.recents.SearchResult
import xyz.graphitenerd.tassel.screens.recents.SearchScreenContent
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.screens.recents.SearchStatus
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Search as a person uses it: typing narrows the list, and the results act like Recents. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class SearchScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val dispatcher get() = mainDispatcherRule.testDispatcher

    private val results = listOf(
        SearchResult(rustBookmarks[3], "Projects"),
        SearchResult(rustBookmarks[2], "Rust / Articles"),
        SearchResult(rustBookmarks[1], "Rust"),
        SearchResult(rustBookmarks[0], "Rust")
    )

    private val loaded = SearchScreenState(
        searchQuery = "rust",
        showSearchResults = true,
        results = results,
        resultsQuery = "rust",
        status = SearchStatus.Loaded
    )

    @Test
    fun typingNarrowsTheResultsAfterThePauseWithNoSubmit() {
        val repo = FakeRepository(rustBookmarks, rustFolders)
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
                RecentScreen(
                    bookmarks = vm.bookmarksPagingData.collectAsLazyPagingItems(),
                    recentScreenState = vm.recentScreenState.value,
                    searchScreenState = vm.searchScreenState.value,
                    onEvent = vm::onEvent
                )
            }
        }
        pump()

        // On Recents the pill is a button that opens search.
        compose.onNodeWithContentDescription("Search bookmarks").performClick()
        pump()
        compose.onNodeWithText("Search").assertExists()
        compose.onNodeWithContentDescription("Back").assertExists()

        compose.onNode(hasSetTextAction()).performTextInput("rust")
        pump()
        advanceBy(SEARCH_DEBOUNCE_MS - 1)
        compose.onAllNodesWithText("Writing a Microservice in Rust").assertCountEquals(0)

        advanceBy(2)
        compose.onNodeWithText("4 bookmarks · titles, links and descriptions").assertExists()
        compose.onNodeWithText("Writing a Microservice in Rust").assertExists()
        compose.onAllNodesWithText("Kotlin Docs").assertCountEquals(0)
    }

    @Test
    fun matchedWordsAreBlackAndUnderlinedAndEachRowNamesItsFolder() {
        compose.setContent { Content(loaded) }

        val title = compose.onNodeWithText("Getting Started – Read Rust", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val span = title.spanStyles.single()
        assertEquals("Rust", title.text.substring(span.start, span.end))
        assertEquals(FontWeight.Black, span.item.fontWeight)
        assertEquals(TextDecoration.Underline, span.item.textDecoration)

        compose.onNodeWithText("github.com · in Rust / Articles", useUnmergedTree = true)
            .assertExists()
        compose.onNodeWithText("4 bookmarks · titles, links and descriptions").assertExists()
    }

    @Test
    fun tappingAResultOpensItsLink() {
        var opened: Bookmark? = null
        compose.setContent { Content(loaded, onOpen = { opened = it }) }

        compose.onNodeWithText("Rust Language Cheat Sheet").performClick()

        assertEquals(rustBookmarks[1], opened)
        val intent = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://cheats.rs/", intent.dataString)
    }

    @Test
    fun aLongPressSelectsAndThenATapSelects() {
        val events = mutableListOf<RecentsEvent>()
        var selection by mutableStateOf(RecentScreenState())
        compose.setContent { Content(loaded, selection = selection, onEvent = { events += it }) }
        compose.onNodeWithText("Rust Language Cheat Sheet").performTouchInput { longClick() }
        assertEquals(
            listOf(RecentsEvent.ToggleSelectionMode, RecentsEvent.SelectBookmark(12L, false)),
            events
        )

        events.clear()
        selection = RecentScreenState(selectedBookmarks = setOf(12L), isSelectionMode = true)
        compose.waitForIdle()
        compose.onNodeWithText("Writing a Microservice in Rust").performClick()
        assertEquals(listOf(RecentsEvent.SelectBookmark(14L, false)), events)
    }

    @Test
    fun aSwipePastTheThresholdDeletesTheResult() {
        var deleted: Bookmark? = null
        compose.setContent { Content(loaded, onDelete = { deleted = it }) }

        // A fast swipe past the left edge, as a person flings a row away.
        compose.onNodeWithText("Rust Language Cheat Sheet").performTouchInput {
            swipe(centerRight, Offset(-width.toFloat(), centerY), durationMillis = 120)
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            dispatcher.scheduler.runCurrent()
            deleted != null
        }

        assertEquals(rustBookmarks[1], deleted)
    }

    @Test
    fun theClearButtonEmptiesTheQuery() {
        val events = mutableListOf<RecentsEvent>()
        compose.setContent { Content(loaded, onEvent = { events += it }) }

        compose.onNodeWithContentDescription("Clear search").performClick()

        assertTrue(RecentsEvent.ClearQuery in events)
    }

    @Test
    fun aQueryWithNoMatchSaysSoAndOffersToClearIt() {
        val events = mutableListOf<RecentsEvent>()
        val empty = SearchScreenState(
            searchQuery = "rsut",
            showSearchResults = true,
            resultsQuery = "rsut",
            status = SearchStatus.Loaded
        )
        compose.setContent { Content(empty, onEvent = { events += it }) }

        compose.onNodeWithText("No bookmarks match “rsut”").assertExists()
        compose.onNodeWithText("Clear search").performClick()
        assertEquals(listOf<RecentsEvent>(RecentsEvent.ClearQuery), events)
    }

    @Test
    fun aFailedSearchOffersToTryAgain() {
        val events = mutableListOf<RecentsEvent>()
        val failed = loaded.copy(results = emptyList(), status = SearchStatus.Failed)
        compose.setContent { Content(failed, onEvent = { events += it }) }

        compose.onNodeWithText("Search stopped").assertExists()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf<RecentsEvent>(RecentsEvent.RetrySearch), events)
    }

    @Test
    fun aSearchWithNothingToShowYetSaysItIsSearching() {
        val searching = SearchScreenState(
            searchQuery = "rust",
            showSearchResults = true,
            status = SearchStatus.Searching
        )
        compose.setContent { Content(searching) }

        compose.onNodeWithText("Searching…").assertExists()
        compose.onNodeWithContentDescription("Loading").assertExists()
    }

    @Test
    fun atDoubleFontSizeEveryControlKeepsItsTarget() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Content(loaded)
            }
        }
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty())
        nodes.forEach { node ->
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription)
                ?: node.config.getOrNull(SemanticsProperties.Text)
            compose.onNode(SemanticsMatcher("node ${node.id}") { it.id == node.id })
                .getUnclippedBoundsInRoot().let {
                    assertTrue("$name height ${it.height}", it.height >= 48.dp)
                    assertTrue("$name width ${it.width}", it.width >= 48.dp)
                }
        }
    }

    @Composable
    private fun Content(
        state: SearchScreenState,
        selection: RecentScreenState = RecentScreenState(),
        onEvent: (RecentsEvent) -> Unit = {},
        onOpen: (Bookmark) -> Unit = {},
        onDelete: (Bookmark) -> Unit = {}
    ) {
        TasselTheme(darkTheme = false) {
            SearchScreenContent(
                state = state,
                selection = selection,
                onEvent = onEvent,
                onBookmarkOpen = onOpen,
                onDelete = onDelete
            )
        }
    }

    /** Runs what the ViewModel has due now, and lets the screen catch up. */
    private fun pump() {
        repeat(5) {
            Snapshot.sendApplyNotifications()
            dispatcher.scheduler.runCurrent()
            compose.waitForIdle()
        }
    }

    /** Moves the test clock of the ViewModel on by [millis], and lets the screen catch up. */
    private fun advanceBy(millis: Long) {
        dispatcher.scheduler.advanceTimeBy(millis)
        pump()
    }
}

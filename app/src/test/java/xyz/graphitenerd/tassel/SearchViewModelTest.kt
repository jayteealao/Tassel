package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.screens.recents.SEARCH_DEBOUNCE_MS
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.screens.recents.SearchStatus
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl

/**
 * Search on Recents follows the typing: it waits for a pause of [SEARCH_DEBOUNCE_MS] on the test
 * clock, with no submit, and its results follow the database afterwards.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class SearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val dispatcher get() = mainDispatcherRule.testDispatcher
    private val repo = FakeRepository(rustBookmarks, rustFolders)

    private fun build(handle: SavedStateHandle = SavedStateHandle()) = BookmarkViewModel(
        repo,
        repo,
        mock(StorageServiceImpl::class.java),
        mock(AccountServiceImpl::class.java),
        handle,
        dispatcher
    )

    @Test
    fun results_wait_for_the_pause_then_show_with_no_submit() {
        val vm = build()
        settle()

        vm.onEvent(RecentsEvent.QueryChanged("rust"))
        awaitNow(vm) { it.searchQuery == "rust" && it.status == SearchStatus.Searching }
        letTheFrameRun()

        advanceBy(SEARCH_DEBOUNCE_MS - 1)
        assertEquals(SearchStatus.Searching, vm.searchScreenState.value.status)
        assertTrue(vm.searchScreenState.value.results.isEmpty())
        assertEquals(0, repo.searchCount)

        advanceBy(2)
        val state = awaitNow(vm) { it.status == SearchStatus.Loaded }
        assertEquals(SearchStatus.Loaded, state.status)
        assertEquals("rust", state.resultsQuery)
        // Newest first, each with the folder it is in.
        assertEquals(listOf(14L, 13L, 12L, 11L), state.results.map { it.bookmark.id })
        assertEquals(
            listOf("Projects", "Rust / Articles", "Rust", "Rust"),
            state.results.map { it.folderLabel }
        )
    }

    @Test
    fun typing_quickly_runs_one_search() {
        val vm = build()
        settle()

        listOf("r", "ru", "rus", "rust").forEach { typed ->
            vm.onEvent(RecentsEvent.QueryChanged(typed))
            awaitNow(vm) { it.searchQuery == typed }
            letTheFrameRun()
            advanceBy(SEARCH_DEBOUNCE_MS / 3)
        }
        assertEquals(0, repo.searchCount)

        advanceBy(SEARCH_DEBOUNCE_MS)
        awaitNow(vm) { it.resultsQuery == "rust" }
        assertEquals(1, repo.searchCount)
    }

    @Test
    fun clearing_the_query_shows_every_bookmark() {
        val vm = build()
        settle()
        vm.onEvent(RecentsEvent.QueryChanged("rust"))
        awaitSettled(vm) { it.resultsQuery == "rust" && it.status == SearchStatus.Loaded }

        vm.onEvent(RecentsEvent.ClearQuery)
        val state = awaitSettled(vm) { it.resultsQuery == "" && it.status == SearchStatus.Loaded }
        assertEquals("", state.searchQuery)
        assertEquals(SearchStatus.Loaded, state.status)
        assertEquals(rustBookmarks.size, state.results.size)
        val newest = rustBookmarks.maxOf { it.creationDate }
        assertEquals(newest, state.results.first().bookmark.creationDate)
    }

    @Test
    fun a_query_with_no_match_loads_no_results() {
        val vm = build()
        settle()

        vm.onEvent(RecentsEvent.QueryChanged("zzzz"))
        awaitSettled(vm) { it.resultsQuery == "zzzz" }

        assertEquals(SearchStatus.Loaded, vm.searchScreenState.value.status)
        assertTrue(vm.searchScreenState.value.results.isEmpty())
    }

    @Test
    fun a_deleted_result_leaves_the_results_with_no_new_search() {
        val vm = build()
        settle()
        vm.onEvent(RecentsEvent.QueryChanged("rust"))
        awaitSettled(vm) { it.resultsQuery == "rust" && it.status == SearchStatus.Loaded }
        val searches = repo.searchCount

        vm.deleteBookmark(listOf(12L))
        val ids = awaitSettled(vm) { it.results.size == 3 }.results.map { it.bookmark.id }
        assertEquals(listOf(14L, 13L, 11L), ids)
        assertEquals(searches, repo.searchCount)
    }

    @Test
    fun a_failed_search_can_be_tried_again() {
        val vm = build()
        settle()
        repo.failSearch = true

        vm.onEvent(RecentsEvent.QueryChanged("rust"))
        awaitSettled(vm) { it.status == SearchStatus.Failed }
        assertEquals(SearchStatus.Failed, vm.searchScreenState.value.status)

        repo.failSearch = false
        vm.onEvent(RecentsEvent.RetrySearch)
        awaitSettled(vm) { it.status == SearchStatus.Loaded }
        assertEquals(SearchStatus.Loaded, vm.searchScreenState.value.status)
        assertEquals(4, vm.searchScreenState.value.results.size)
    }

    @Test
    fun a_restored_query_searches_again_by_itself() {
        val handle = SavedStateHandle()
        val first = build(handle)
        settle()
        first.onEvent(RecentsEvent.QueryChanged("rust"))
        awaitSettled(first) { it.resultsQuery == "rust" && it.status == SearchStatus.Loaded }

        val second = build(handle.recreated())
        val state = awaitSettled(second) { it.results.isNotEmpty() }
        assertEquals("rust", state.searchQuery)
        assertTrue(state.showSearchResults)
        assertEquals(SearchStatus.Loaded, state.status)
        assertEquals(4, state.results.size)
    }

    /** Runs what is due now, with the snapshot writes of the screen state applied. */
    private fun pump() {
        repeat(5) {
            Snapshot.sendApplyNotifications()
            dispatcher.scheduler.runCurrent()
        }
    }

    /** Moves the test clock on by [millis] and runs what fell due. */
    private fun advanceBy(millis: Long) {
        dispatcher.scheduler.advanceTimeBy(millis)
        pump()
    }

    /**
     * The screen state once [ready] holds, running only what is due now on the test clock. The
     * transform recomposes on a frame clock of its own, so the state can lag the events by a frame.
     */
    private fun awaitNow(
        vm: BookmarkViewModel,
        ready: (SearchScreenState) -> Boolean
    ): SearchScreenState = await(vm, ready, ::pump)

    /** The screen state once [ready] holds, running everything due, the debounce included. */
    private fun awaitSettled(
        vm: BookmarkViewModel,
        ready: (SearchScreenState) -> Boolean
    ): SearchScreenState = await(vm, ready, ::settle)

    private fun await(
        vm: BookmarkViewModel,
        ready: (SearchScreenState) -> Boolean,
        run: () -> Unit
    ): SearchScreenState {
        val deadline = System.nanoTime() + 5_000_000_000L
        run()
        while (!ready(vm.searchScreenState.value) && System.nanoTime() < deadline) {
            Thread.sleep(5)
            run()
        }
        return vm.searchScreenState.value
    }

    /**
     * Lets the transform finish the frame that showed a new query, so the search request it sends
     * is on the test clock before the clock moves. Real time passes; the test clock does not.
     */
    private fun letTheFrameRun() {
        repeat(20) {
            Thread.sleep(5)
            pump()
        }
    }

    /** Runs everything, the debounce included. */
    private fun settle() {
        repeat(3) {
            Snapshot.sendApplyNotifications()
            dispatcher.scheduler.advanceUntilIdle()
        }
    }
}

/** Folders Home, Rust, Rust / Articles and Projects. */
val rustFolders = listOf(
    BookmarkFolder(id = 1, name = "HOME", parentId = null),
    BookmarkFolder(id = 2, name = "Rust", parentId = 1),
    BookmarkFolder(id = 3, name = "Articles", parentId = 2),
    BookmarkFolder(id = 4, name = "Projects", parentId = 1)
)

/** Four bookmarks about Rust in those folders, and two that do not match "rust". */
val rustBookmarks = listOf(
    Bookmark(
        id = 11,
        rawUrl = "https://readrust.net/getting-started",
        title = "Getting Started – Read Rust",
        folderId = 2,
        creationDate = 1_000
    ),
    Bookmark(
        id = 12,
        rawUrl = "https://cheats.rs/",
        title = "Rust Language Cheat Sheet",
        folderId = 2,
        creationDate = 2_000
    ),
    Bookmark(
        id = 13,
        rawUrl = "https://github.com/ctjhoa/rust-learning",
        title = "GitHub - ctjhoa/rust-learning: A bunch of links to blog posts, articles, videos",
        folderId = 3,
        creationDate = 3_000
    ),
    Bookmark(
        id = 14,
        rawUrl = "https://goldsborough.me/rust/web/2018/02/01/microservice/",
        title = "Writing a Microservice in Rust",
        folderId = 4,
        creationDate = 4_000
    ),
    Bookmark(
        id = 15,
        rawUrl = "https://kotlinlang.org/docs/home.html",
        title = "Kotlin Docs",
        folderId = 1,
        creationDate = 5_000
    ),
    Bookmark(
        id = 16,
        rawUrl = "https://www.seriouseats.com/",
        title = "Serious Eats",
        creationDate = 6_000
    )
)

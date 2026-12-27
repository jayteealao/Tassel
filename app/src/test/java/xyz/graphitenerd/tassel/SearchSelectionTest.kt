package xyz.graphitenerd.tassel

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.repository.SEARCH_RESULT_LIMIT
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentScreenState
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.screens.recents.SearchStatus

/** In Search, only a bookmark that the search shows can be selected, and so deleted or moved. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SearchSelectionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val dispatcher get() = mainDispatcherRule.testDispatcher
    private val aboutRust = setOf(11L, 12L, 13L, 14L)

    private fun BookmarkViewModel.search(query: String): SearchScreenState {
        onEvent(RecentsEvent.QueryChanged(query))
        return dispatcher.awaitState(searchScreenState) {
            it.searchQuery == query && it.resultsQuery == query && it.status != SearchStatus.Searching
        }
    }

    /** Long-presses bookmark [id], as the rows do. */
    private fun BookmarkViewModel.longPress(id: Long) {
        onEvent(RecentsEvent.ToggleSelectionMode)
        onEvent(RecentsEvent.SelectBookmark(id, false))
        awaitSelection { it == setOf(id) }
    }

    private fun BookmarkViewModel.awaitSelection(ready: (Set<Long>) -> Boolean): RecentScreenState =
        dispatcher.awaitState(recentScreenState) { ready(it.selectedBookmarks) }

    @Test
    fun select_all_takes_only_the_results_and_the_others_stay_after_a_delete() {
        val repo = FakeRepository(rustBookmarks, rustFolders)
        val vm = bookmarkViewModel(repo, dispatcher)
        vm.search("rust")
        vm.longPress(12)

        vm.onEvent(RecentsEvent.SelectAll)
        val selected = vm.awaitSelection { it.size > 1 }.selectedBookmarks
        assertEquals(aboutRust, selected)

        vm.deleteBookmark(selected.toList())
        dispatcher.awaitState(vm.searchScreenState) { it.results.isEmpty() }
        assertEquals(setOf(15L, 16L), runBlocking { repo.getAllBookmarkIds() }.toSet())
    }

    @Test
    fun select_all_takes_the_rows_that_show_when_more_match() {
        val many = List(SEARCH_RESULT_LIMIT + 50) {
            Bookmark(id = it + 1L, rawUrl = "https://rust.example/$it", creationDate = it + 1L)
        }
        val vm = bookmarkViewModel(FakeRepository(many, rustFolders), dispatcher)
        val shown = vm.search("rust").results.map { it.bookmark.id }
        vm.longPress(shown.first())

        vm.onEvent(RecentsEvent.SelectAll)

        val selected = vm.awaitSelection { it.size > 1 }.selectedBookmarks
        assertEquals(SEARCH_RESULT_LIMIT, selected.size)
        assertEquals(shown.toSet(), selected)
    }

    @Test
    fun select_all_on_recents_still_takes_every_bookmark() {
        val vm = bookmarkViewModel(FakeRepository(rustBookmarks, rustFolders), dispatcher)
        vm.longPress(12)

        vm.onEvent(RecentsEvent.SelectAll)

        val selected = vm.awaitSelection { it.size > 1 }.selectedBookmarks
        assertEquals(rustBookmarks.map { it.id }.toSet(), selected)
    }

    @Test
    fun a_new_search_unselects_the_rows_that_it_does_not_show() {
        val vm = bookmarkViewModel(FakeRepository(rustBookmarks, rustFolders), dispatcher)
        vm.search("rust")
        vm.longPress(12)
        vm.onEvent(RecentsEvent.SelectBookmark(13, false))
        vm.awaitSelection { it == setOf(12L, 13L) }

        vm.search("cheat")
        assertEquals(setOf(12L), vm.recentScreenState.value.selectedBookmarks)

        // The dropped row does not come back selected with its search.
        vm.search("rust")
        dispatcher.settle()
        assertEquals(setOf(12L), vm.recentScreenState.value.selectedBookmarks)

        // With no selected row left, the selection ends.
        vm.search("kotlin")
        val none = vm.recentScreenState.value
        assertEquals(emptySet<Long>(), none.selectedBookmarks)
        assertFalse(none.isSelectionMode)
    }

    @Test
    fun a_failed_search_shows_no_row_and_ends_the_selection() {
        val repo = FakeRepository(rustBookmarks, rustFolders)
        val vm = bookmarkViewModel(repo, dispatcher)
        vm.search("rust")
        vm.longPress(12)

        repo.failSearch = true
        assertEquals(SearchStatus.Failed, vm.search("cheat").status)

        assertEquals(emptySet<Long>(), vm.recentScreenState.value.selectedBookmarks)
        assertFalse(vm.recentScreenState.value.isSelectionMode)
    }

    @Test
    fun a_selection_in_a_search_comes_back_after_a_process_death() {
        val repo = FakeRepository(rustBookmarks, rustFolders)
        val handle = SavedStateHandle()
        val first = bookmarkViewModel(repo, dispatcher, handle)
        first.search("rust")
        first.longPress(12)

        val second = bookmarkViewModel(repo, dispatcher, handle.recreated())
        dispatcher.awaitState(second.searchScreenState) { it.results.size == aboutRust.size }
        dispatcher.settle()

        assertEquals(setOf(12L), second.recentScreenState.value.selectedBookmarks)
        assertEquals(true, second.recentScreenState.value.isSelectionMode)
    }
}

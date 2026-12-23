package xyz.graphitenerd.tassel

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionScreen
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionUiState
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionViewModel
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * A smart collection: its title and count, a selection bar with a way out, and what it shows while
 * it loads, when it is empty and when it fails.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class SmartCollectionScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_800_000_000_000L

    /** Twelve bookmarks saved this week, the newest first. */
    private val thisWeek = (1..12).map {
        Bookmark(
            id = it.toLong(),
            rawUrl = "https://site$it.example/page",
            title = "Saved page $it",
            creationDate = now - TimeUnit.HOURS.toMillis(it.toLong())
        )
    }

    private fun states(refresh: LoadState) = LoadStates(
        refresh = refresh,
        prepend = LoadState.NotLoading(endOfPaginationReached = true),
        append = LoadState.NotLoading(endOfPaginationReached = true)
    )

    private val loadedStates = states(LoadState.NotLoading(endOfPaginationReached = true))

    /** The collection "This week" on a real ViewModel over [thisWeek]. */
    private fun showThisWeek() {
        val repo = FakeRepository(thisWeek, rustFolders, now = { now })
        val vm = SmartCollectionViewModel(
            repo,
            repo,
            UnconfinedTestDispatcher(),
            SavedStateHandle(),
            SmartCollection.RecentlyAdded.id
        )
        // Fixed rows: a state flow shows its page on the first frame, which the paging of a whole
        // suite run can otherwise hold back; selection, count and events are the ViewModel's own.
        val rows = MutableStateFlow(PagingData.from(thisWeek, loadedStates))
        compose.setContent {
            TasselTheme(darkTheme = false) {
                val count by vm.count.collectAsState()
                SmartCollectionScreen(
                    collection = SmartCollection.RecentlyAdded,
                    bookmarks = rows.collectAsLazyPagingItems(),
                    state = vm.uiState.value,
                    onEvent = vm::onEvent,
                    onBackClick = {},
                    count = count
                )
            }
        }
        awaitText("Saved page 1")
    }

    /** The collection over fixed [data] and [state]. */
    @Composable
    private fun Fixed(
        data: PagingData<Bookmark>,
        state: SmartCollectionUiState,
        count: Int? = null
    ) {
        TasselTheme(darkTheme = false) {
            val items = remember { MutableStateFlow(data) }.collectAsLazyPagingItems()
            SmartCollectionScreen(
                collection = SmartCollection.RecentlyAdded,
                bookmarks = items,
                state = state,
                onEvent = {},
                onBackClick = {},
                count = count
            )
        }
    }

    @Test
    fun theTitleAndTheCountShow() {
        showThisWeek()
        awaitText("12 saved in the last 7 days")
        compose.onNodeWithText("This week").assertExists()
        compose.onNodeWithText("12 saved in the last 7 days").assertExists()
    }

    @Test
    fun aLongPressSelectsTheRowAndShowsTheSelectionBar() {
        showThisWeek()

        compose.onNodeWithText("Saved page 2").performTouchInput { longClick() }
        awaitText("1 selected")

        compose.onNodeWithContentDescription("Clear selection").assertExists()
        compose.onNodeWithContentDescription("Move to folder").assertExists()
        compose.onNodeWithContentDescription("Delete").assertExists()
        compose.onAllNodesWithContentDescription("Select all").assertCountEquals(0)
        compose.onNodeWithText("Saved page 2").assertIsSelected()
    }

    @Test
    fun clearSelectionEndsTheSelection() {
        showThisWeek()
        compose.onNodeWithText("Saved page 2").performTouchInput { longClick() }
        awaitText("1 selected")

        compose.onNodeWithContentDescription("Clear selection").performClick()
        awaitGone("1 selected")

        compose.onNodeWithText("This week").assertExists()
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }

    @Test
    fun backInSelectionEndsTheSelection() {
        showThisWeek()
        compose.onNodeWithText("Saved page 2").performTouchInput { longClick() }
        awaitText("1 selected")

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        awaitGone("1 selected")

        compose.onNodeWithText("This week").assertExists()
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }

    @Test
    fun whileLoadingSkeletonRowsShow() {
        compose.setContent {
            Fixed(PagingData.empty(states(LoadState.Loading)), SmartCollectionUiState())
        }
        compose.onNodeWithContentDescription("Loading").assertExists()
        compose.onNodeWithText("Saved in the last 7 days").assertExists()
        compose.onAllNodesWithText("Nothing saved this week").assertCountEquals(0)
    }

    @Test
    fun anEmptyCollectionSaysWhyAndOffersToAddABookmark() {
        compose.setContent {
            Fixed(
                PagingData.from(
                    emptyList(),
                    states(LoadState.NotLoading(endOfPaginationReached = true))
                ),
                SmartCollectionUiState(),
                count = 0
            )
        }
        awaitText("Nothing saved this week")
        compose.onNodeWithText("Links you save in the next 7 days collect here.").assertExists()
        compose.onNodeWithText("Add bookmark").assertExists()
        // The empty state says it once; no "0 saved in the last 7 days" line above it.
        compose.onAllNodesWithText("0 saved in the last 7 days").assertCountEquals(0)
    }

    @Test
    fun aFailedLoadSaysSo() {
        compose.setContent {
            Fixed(
                PagingData.empty(states(LoadState.Error(IllegalStateException("disk")))),
                SmartCollectionUiState()
            )
        }
        awaitText("Couldn’t load this collection")
        compose.onNodeWithText("Try again").assertExists()
        compose.onAllNodesWithText("Nothing saved this week").assertCountEquals(0)
    }

    private fun awaitText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitGone(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }
}

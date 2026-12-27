package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.screens.recents.RecentScreenState
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** What Recents shows while it loads, when it is empty, when it fails, and with bookmarks. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class RecentsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val titled = Bookmark(id = 1, rawUrl = "https://www.example.com/a", title = "A page")
    private val untitled = Bookmark(id = 2, rawUrl = "https://kotlinlang.org/docs/home.html")

    private fun states(refresh: LoadState) = LoadStates(
        refresh = refresh,
        prepend = LoadState.NotLoading(endOfPaginationReached = true),
        append = LoadState.NotLoading(endOfPaginationReached = true)
    )

    private val loaded = states(LoadState.NotLoading(endOfPaginationReached = true))

    /**
     * Recents over [data]. A state flow keeps the page cached, so the list shows it on the first
     * frame instead of waiting for the main dispatcher to hand it over.
     */
    @Composable
    private fun Screen(
        data: PagingData<Bookmark>,
        state: RecentScreenState = RecentScreenState(),
        onAdd: () -> Unit = {},
        onUndo: (List<Bookmark>) -> Unit = {},
        onEdit: (Long) -> Unit = {}
    ) {
        TasselTheme(darkTheme = false) {
            val items = remember { MutableStateFlow(data) }.collectAsLazyPagingItems()
            RecentScreen(
                bookmarks = items,
                recentScreenState = state,
                onNavigateToAddNew = onAdd,
                onUndoDelete = onUndo,
                onEditBookmark = onEdit
            )
        }
    }

    @Test
    fun whileLoadingSkeletonRowsShowAndNoEmptyState() {
        compose.setContent { Screen(PagingData.empty(states(LoadState.Loading))) }
        compose.onNodeWithContentDescription("Loading").assertExists()
        compose.onAllNodesWithText("No bookmarks yet").assertCountEquals(0)
    }

    @Test
    fun anEmptyListExplainsAndOffersToAddABookmark() {
        var added = 0
        compose.setContent { Screen(PagingData.from(emptyList(), loaded), onAdd = { added++ }) }
        awaitText("No bookmarks yet")
        compose.onNodeWithText("No bookmarks yet").assertExists()
        compose.onAllNodesWithContentDescription("Loading").assertCountEquals(0)
        compose.onNodeWithText("Add a bookmark").performClick()
        assertEquals(1, added)
    }

    @Test
    fun aFailedLoadShowsTheNoticeAndNotTheEmptyState() {
        compose.setContent {
            Screen(PagingData.empty(states(LoadState.Error(IllegalStateException("disk")))))
        }
        awaitText("Couldn’t load your bookmarks")
        compose.onNodeWithText("Couldn’t load your bookmarks").assertExists()
        compose.onAllNodesWithText("No bookmarks yet").assertCountEquals(0)
    }

    @Test
    fun rowsShowTheirTitlesAndAnUntitledRowShowsItsHostAndPath() {
        compose.setContent { Screen(PagingData.from(listOf(titled, untitled), loaded)) }
        awaitText("A page")
        compose.onNodeWithText("A page").assertExists()
        // The host and path stand in for the missing title; the host line under it stays the host.
        compose.onAllNodesWithText("kotlinlang.org/docs/home.html", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onAllNodesWithText("No bookmarks yet").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Loading").assertCountEquals(0)
    }

    @Test
    fun theControlsAreNamedAndImagesAreNotDescribed() {
        val withIcon = titled.copy(favIcon = "https://icon.invalid/favicon.ico")
        compose.setContent { Screen(PagingData.from(listOf(withIcon, untitled), loaded)) }
        compose.onNodeWithContentDescription("Open menu").assertHasClickAction()
        compose.onNodeWithContentDescription("Add bookmark").assertHasClickAction()
        compose.onNodeWithContentDescription("Search bookmarks").assertHasClickAction()
        awaitText("A page")
        listOf("thumbnail", "favicon", "image").forEach { word ->
            compose.onAllNodes(
                hasContentDescription(word, substring = true, ignoreCase = true),
                useUnmergedTree = true
            ).assertCountEquals(0)
        }
    }

    @Test
    fun atDoubleFontSizeTheControlsKeepTheirTargets() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Screen(PagingData.from(listOf(titled, untitled), loaded))
            }
        }
        awaitText("A page")
        listOf("Open menu", "Add bookmark", "Search bookmarks").forEach {
            compose.onNodeWithContentDescription(it).assertTarget(it)
        }
        compose.onNodeWithText("A page").assertTarget("row")
    }

    @Test
    fun aDeletedBookmarkIsNamedInTheSnackbarAndCanBeUndone() {
        var undone: List<Bookmark>? = null
        compose.setContent {
            Screen(
                PagingData.from(listOf(untitled), loaded),
                state = RecentScreenState(deletedBookmarks = listOf(titled)),
                onUndo = { undone = it }
            )
        }
        compose.onNodeWithText("Deleted “A page”").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(listOf(titled), undone)
    }

    @Test
    fun aSlowSwipeRightPastTheThresholdEditsTheRow() {
        val edited = mutableListOf<Long>()
        compose.setContent {
            Screen(PagingData.from(listOf(titled, untitled), loaded), onEdit = { edited += it })
        }
        awaitText("A page")

        compose.onNodeWithText("A page").slowSwipe(0.85f)

        assertEquals(listOf(titled.id), edited)
    }

    @Test
    fun deletingTheSelectionDeletesItAndEndsTheSelection() {
        val deleted = mutableListOf<List<Long>>()
        val events = mutableListOf<RecentsEvent>()
        compose.setContent {
            TasselTheme(darkTheme = false) {
                val items = remember {
                    MutableStateFlow(PagingData.from(listOf(titled, untitled), loaded))
                }.collectAsLazyPagingItems()
                RecentScreen(
                    bookmarks = items,
                    recentScreenState = RecentScreenState(
                        selectedBookmarks = setOf(titled.id),
                        isSelectionMode = true
                    ),
                    onEvent = { events += it },
                    onDeleteBookmarks = { deleted += it }
                )
            }
        }
        awaitText("1 selected")

        compose.onNodeWithContentDescription("Delete").performClick()

        assertEquals(listOf(listOf(titled.id)), deleted)
        assertTrue(RecentsEvent.ClearSelection in events)
    }

    @Test
    fun inSelectionModeARowNeitherSwipesNorOffersItsActions() {
        val edited = mutableListOf<Long>()
        compose.setContent {
            Screen(
                PagingData.from(listOf(titled, untitled), loaded),
                state = RecentScreenState(isSelectionMode = true),
                onEdit = { edited += it }
            )
        }
        awaitText("A page")

        compose.onNodeWithText("A page").slowSwipe(0.85f)

        assertTrue(edited.isEmpty())
        val config = compose.onNodeWithText("A page").fetchSemanticsNode().config
        assertNull(config.getOrNull(SemanticsActions.CustomActions))
    }

    /** A slow drag of [fraction] of the row's width, held still before letting go. */
    private fun SemanticsNodeInteraction.slowSwipe(fraction: Float) {
        performTouchInput {
            val distance = width * fraction
            down(center)
            repeat(20) { moveBy(Offset(distance / 20, 0f), delayMillis = 100) }
            moveBy(Offset.Zero, delayMillis = 300)
            up()
        }
        compose.waitForIdle()
    }

    /**
     * Waits for the list to show [text]. Paging hands its first page to the list through the main
     * dispatcher, which can lag a frame behind the composition when other tests ran before.
     */
    private fun awaitText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun SemanticsNodeInteraction.assertTarget(name: String) {
        val bounds = getUnclippedBoundsInRoot()
        assertTrue("$name height ${bounds.height}", bounds.height >= 48.dp)
        assertTrue("$name width ${bounds.width}", bounds.width >= 48.dp)
    }
}

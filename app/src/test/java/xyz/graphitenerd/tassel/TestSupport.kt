package xyz.graphitenerd.tassel

import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import kotlin.math.sign
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestDispatcher
import org.mockito.Mockito.mock
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.CloudSync
import xyz.graphitenerd.tassel.data.repository.Deletions
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.share.LinkPreviewer
import xyz.graphitenerd.tassel.screens.share.PageDetails
import xyz.graphitenerd.tassel.service.StorageService

/** The load states of a list whose first page is [refresh] and that has no more pages. */
fun loadStates(refresh: LoadState) = LoadStates(
    refresh = refresh,
    prepend = LoadState.NotLoading(endOfPaginationReached = true),
    append = LoadState.NotLoading(endOfPaginationReached = true)
)

/** The load states of a list that has loaded every row. */
val allLoaded = loadStates(LoadState.NotLoading(endOfPaginationReached = true))

/** The sync of a phone that is signed out: it sends nothing. */
fun signedOutSync(db: AppDatabase, scope: CoroutineScope) = FakeAccountService().let {
    CloudSync(db, mock(StorageService::class.java), it, Deletions(db, it), {}, scope)
}

/** The bookmarks of a phone that is signed out. */
fun signedOutBookmarks(db: AppDatabase, scope: CoroutineScope) = BookmarkRepository(
    db.bookmarkDao(),
    signedOutSync(db, scope),
    Deletions(db, FakeAccountService()),
    scope
)

/** The form of Add and Edit. Its pages say what [previewer] gives; without one they give nothing. */
fun bookmarkForm(
    bookmarks: IBookmarkRepository,
    folders: IFolderRepository,
    dispatcher: CoroutineDispatcher,
    savedState: SavedStateHandle = SavedStateHandle(),
    route: TasselRoute? = null,
    previewer: LinkPreviewer = LinkPreviewer { null }
) = NewBookmarkViewModel(
    bookmarks,
    folders,
    dispatcher,
    PageDetails(bookmarks, previewer),
    CoroutineScope(SupervisorJob() + dispatcher),
    savedState,
    route
)

/** The ViewModel of Recents over [repository], signed out, with no cloud behind it. */
fun bookmarkViewModel(
    repository: FakeRepository,
    dispatcher: TestDispatcher,
    savedState: SavedStateHandle = SavedStateHandle()
) = BookmarkViewModel(
    repository,
    repository,
    savedState,
    dispatcher
)

/**
 * Waits for the screen to show [text]. Paging hands its first page to the list through the main
 * dispatcher, which can lag a frame behind the composition when other tests ran before.
 */
fun ComposeTestRule.awaitText(text: String) {
    waitUntil(timeoutMillis = 5_000) {
        onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
}

/** Waits until the screen no longer shows [text]. */
fun ComposeTestRule.awaitGone(text: String) {
    waitUntil(timeoutMillis = 5_000) {
        onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
    }
}

/**
 * A slow drag that moves [row] by [fraction] of its width (negative is to the left), held still
 * before letting go. The finger goes further by the touch slop, which the row does not follow.
 * With [hold] false the finger lifts while it still moves, slower than the 125 dp a second from
 * which Compose takes it as a fling.
 */
fun ComposeTestRule.slowSwipe(
    row: SemanticsNodeInteraction,
    fraction: Float,
    hold: Boolean = true
) {
    row.performTouchInput {
        val distance = width * fraction + sign(fraction) * viewConfiguration.touchSlop
        down(center)
        // A move every 10 ms: with 40 ms or more between two, Compose takes the finger as still.
        repeat(300) { moveBy(Offset(distance / 300, 0f), delayMillis = 10) }
        if (hold) moveBy(Offset.Zero, delayMillis = 300)
        up()
    }
    waitForIdle()
}

/** Applies the pending state writes and runs everything on the test clock, delays included. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestDispatcher.settle() {
    repeat(3) {
        Snapshot.sendApplyNotifications()
        scheduler.advanceUntilIdle()
    }
}

/**
 * The value of [state] once [ready] holds; fails when that takes more than five seconds. The
 * screen states follow on a frame clock of their own, so real time has to pass as well.
 */
fun <T> TestDispatcher.awaitState(state: State<T>, ready: (T) -> Boolean): T {
    val deadline = System.nanoTime() + 5_000_000_000L
    settle()
    while (!ready(state.value)) {
        check(System.nanoTime() < deadline) { "The state did not get ready in 5 s: ${state.value}" }
        Thread.sleep(5)
        settle()
    }
    return state.value
}

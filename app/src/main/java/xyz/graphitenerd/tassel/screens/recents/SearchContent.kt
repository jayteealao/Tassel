package xyz.graphitenerd.tassel.screens.recents

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.EmptyBookmarkFolder
import xyz.graphitenerd.tassel.ui.SmartCollectionsSection
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.TasselSearchBar
import xyz.graphitenerd.tassel.ui.components.Notice
import xyz.graphitenerd.tassel.ui.components.NoticeTone
import xyz.graphitenerd.tassel.ui.components.SkeletonRow
import xyz.graphitenerd.tassel.ui.rowSwipeActions
import xyz.graphitenerd.tassel.ui.search.resultCountLine
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * Search, under the "Search" bar that [RecentScreen] draws: the pill with ×, then the results of
 * what the person types, with no submit. Results are the rows of Recents: tap opens the link,
 * a long press selects, a swipe right edits and a swipe left deletes; the matched words are marked and each row names its
 * folder. While a search waits or runs with nothing to show, skeleton rows say so; a failed
 * search offers to try again; no match says so and offers to clear the query.
 */
@Composable
fun SearchScreenContent(
    state: SearchScreenState,
    selection: RecentScreenState,
    onEvent: (RecentsEvent) -> Unit,
    modifier: Modifier = Modifier,
    smartCollections: List<SmartCollectionWithCount> = emptyList(),
    onCollectionClick: (SmartCollection) -> Unit = {},
    onBookmarkOpen: (Bookmark) -> Unit = {},
    onDelete: (Bookmark) -> Unit = {},
    onEditBookmark: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gutter = Modifier.padding(horizontal = DesignTokens.Space.gutter)
    val focus = remember { FocusRequester() }
    // The pill of Recents opened this screen; its own pill takes the focus and the keyboard, once.
    var focusAsked by remember { mutableStateOf(false) }

    val failed = state.status == SearchStatus.Failed
    val showResults = !failed && state.results.isNotEmpty()
    val noMatch = state.status == SearchStatus.Loaded && state.results.isEmpty()

    LazyColumn(modifier.fillMaxSize()) {
        item(key = "search", contentType = "search") {
            SearchHeader(
                state = state,
                onEvent = onEvent,
                focusRequester = focus,
                // The chips show over results and over the full list, not over a message.
                smartCollections = if (showResults || state.searchQuery.isBlank()) {
                    smartCollections
                } else {
                    emptyList()
                },
                onCollectionClick = onCollectionClick
            )
            // Asked from inside the item, so the pill exists when it is asked: a lazy item is
            // composed after the screen's own effects can run. The flag stops a pill that scrolls
            // back into view from taking the focus again.
            LaunchedEffect(Unit) {
                if (!focusAsked) {
                    focusAsked = true
                    runCatching { focus.requestFocus() }
                }
            }
        }

        when {
            failed -> item(key = "failed", contentType = "notice") {
                Notice(
                    title = "Search stopped",
                    body = "Tassel couldn’t read your bookmarks on this phone.",
                    tone = NoticeTone.Error,
                    actionLabel = "Try again",
                    onAction = { onEvent(RecentsEvent.RetrySearch) },
                    modifier = Modifier.padding(top = DesignTokens.Space.space4)
                )
            }

            showResults -> {
                item(key = "count", contentType = "count") {
                    Text(
                        text = resultCountLine(state.results.size, state.searchQuery),
                        color = tasselColors().textSecondary,
                        fontSize = DesignTokens.Type.textSm,
                        modifier = Modifier
                            .padding(
                                start = DesignTokens.Space.gutter,
                                end = DesignTokens.Space.gutter,
                                top = DesignTokens.Space.space3,
                                bottom = DesignTokens.Space.space1
                            )
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                items(
                    items = state.results,
                    key = { it.bookmark.id },
                    contentType = { "bookmark" }
                ) { result ->
                    val bookmark = result.bookmark
                    val isSelected = selection.selectedBookmarks.contains(bookmark.id)
                    val selectionMode = selection.isSelectionMode
                    val edit = { onEditBookmark(bookmark.id) }
                    val delete: () -> Unit = { scope.launch { onDelete(bookmark) } }
                    SwipeBox(
                        modifier = gutter,
                        onDelete = delete,
                        onEdit = edit,
                        enabled = !selectionMode
                    ) {
                        BookmarkCard(
                            bookmark = bookmark,
                            isSelected = isSelected,
                            selectionEnabled = selectionMode,
                            accessibilityActions =
                                if (selectionMode) emptyList() else rowSwipeActions(edit, delete),
                            query = state.resultsQuery,
                            folderLabel = result.folderLabel,
                            onClick = {
                                if (selection.isSelectionMode) {
                                    onEvent(RecentsEvent.SelectBookmark(bookmark.id, isSelected))
                                } else {
                                    onBookmarkOpen(bookmark)
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, bookmark.rawUrl.toUri())
                                    )
                                }
                            },
                            onLongPress = {
                                if (!selection.isSelectionMode) {
                                    onEvent(RecentsEvent.ToggleSelectionMode)
                                    onEvent(RecentsEvent.SelectBookmark(bookmark.id, false))
                                }
                            }
                        )
                    }
                }
            }

            noMatch && state.searchQuery.isBlank() -> item(key = "empty", contentType = "empty") {
                EmptyBookmarkFolder(modifier = gutter)
            }

            noMatch -> item(key = "no-match", contentType = "empty") {
                EmptyBookmarkFolder(
                    modifier = gutter,
                    title = "No bookmarks match “${state.searchQuery}”",
                    body = "Check the spelling, or search by site, like github.com.",
                    icon = Icons.Outlined.Search,
                    actionLabel = "Clear search",
                    actionIcon = null,
                    onAddBookmark = { onEvent(RecentsEvent.ClearQuery) }
                )
            }

            else -> item(key = "searching", contentType = "loading") {
                Column {
                    Text(
                        text = "Searching…",
                        color = tasselColors().textSecondary,
                        fontSize = DesignTokens.Type.textSm,
                        modifier = Modifier
                            .padding(
                                start = DesignTokens.Space.gutter,
                                end = DesignTokens.Space.gutter,
                                top = DesignTokens.Space.space3,
                                bottom = DesignTokens.Space.space1
                            )
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Column(gutter.semantics { contentDescription = "Loading" }) {
                        repeat(SEARCH_LOADING_ROWS) { SkeletonRow() }
                    }
                }
            }
        }
    }
}

/** The pill with ×, the collection chips when given, and one ink rule inside the gutter. */
@Composable
private fun SearchHeader(
    state: SearchScreenState,
    onEvent: (RecentsEvent) -> Unit,
    focusRequester: FocusRequester,
    smartCollections: List<SmartCollectionWithCount>,
    onCollectionClick: (SmartCollection) -> Unit
) {
    val gutter = PaddingValues(horizontal = DesignTokens.Space.gutter)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = DesignTokens.Space.space5),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space4)
    ) {
        TasselSearchBar(
            searchScreenState = state,
            onEvent = onEvent,
            modifier = Modifier.padding(gutter),
            onClear = { onEvent(RecentsEvent.ClearQuery) },
            focusRequester = focusRequester
        )
        SmartCollectionsSection(
            collections = smartCollections,
            onCollectionClick = onCollectionClick,
            contentPadding = gutter
        )
        Box(
            Modifier
                .padding(gutter)
                .fillMaxWidth()
                .height(DesignTokens.Radius.hairlineWidth)
                .background(tasselColors().hairline)
        )
    }
}

/** How many skeleton rows show while a search with nothing to show yet waits or runs. */
private const val SEARCH_LOADING_ROWS = 6

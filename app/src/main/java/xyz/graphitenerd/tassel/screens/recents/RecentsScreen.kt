package xyz.graphitenerd.tassel.screens.recents

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.net.toUri
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.EmptyBookmarkFolder
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.HomeAppBar
import xyz.graphitenerd.tassel.ui.NestedTopBar
import xyz.graphitenerd.tassel.ui.SelectionTopBar
import xyz.graphitenerd.tassel.ui.SmartCollectionsSection
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.TasselSearchBar
import xyz.graphitenerd.tassel.ui.bookmarkRowTitle
import xyz.graphitenerd.tassel.ui.components.Hairline
import xyz.graphitenerd.tassel.ui.components.Notice
import xyz.graphitenerd.tassel.ui.components.NoticeTone
import xyz.graphitenerd.tassel.ui.components.SkeletonRow
import xyz.graphitenerd.tassel.ui.components.TasselSnackbar
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetEvents
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord
import xyz.graphitenerd.tassel.ui.rowSwipeActions
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * Recents: the search pill and the collection chips above one ink rule, then the newest bookmarks.
 * Skeleton rows show while the list loads; an empty list says how to add the first bookmark.
 * A tap on the pill opens Search under a nested "Search" bar; Back leaves a selection first,
 * then Search.
 */
@Composable
fun RecentScreen(
    bookmarks: LazyPagingItems<Bookmark>,
    recentScreenState: RecentScreenState,
    folderSheetState: FolderSheetUiState = FolderSheetUiState(),
    folderSheetEvents: FolderSheetEvents = FolderSheetEvents(),
    onMoveSelected: (List<Long>) -> Unit = {},
    onConfirmMove: (List<Long>) -> Unit = {},
    searchScreenState: SearchScreenState = SearchScreenState(),
    onEvent: (RecentsEvent) -> Unit = {},
    onDeleteBookmarks: (List<Long>) -> Unit = {},
    onUndoDelete: (List<Bookmark>) -> Unit = {},
    onDeleteSnackbarDone: (List<Bookmark>) -> Unit = {},
    smartCollections: List<SmartCollectionWithCount> = emptyList(),
    onCollectionClick: (SmartCollection) -> Unit = {},
    onBookmarkOpen: (Bookmark) -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    onNavigateToAddNew: () -> Unit = {},
    onUndoMove: (MoveRecord) -> Unit = {},
    onMoveSnackbarDone: () -> Unit = {},
    onEditBookmark: (Long) -> Unit = {}
) {
    val selected = recentScreenState.selectedBookmarks.toList()
    val snackbarHostState = remember { SnackbarHostState() }
    FolderBottomSheet(
        state = folderSheetState,
        events = folderSheetEvents,
        onConfirm = { onConfirmMove(selected) }
    )
    Scaffold(
        containerColor = tasselColors().ground,
        // The app frame keeps the content clear of the system bars already.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            if (recentScreenState.isSelectionMode) {
                SelectionTopBar(
                    selectedCount = recentScreenState.selectedBookmarks.size,
                    onCloseSelection = { onEvent(RecentsEvent.ClearSelection) },
                    onDelete = {
                        onDeleteBookmarks(selected)
                        onEvent(RecentsEvent.ClearSelection)
                    },
                    onMoveToFolder = { onMoveSelected(selected) },
                    onSelectAll = { onEvent(RecentsEvent.SelectAll) }
                )
            } else if (searchScreenState.showSearchResults) {
                NestedTopBar(
                    title = "Search",
                    onBack = { onEvent(RecentsEvent.ShowSearchResults(false)) }
                )
            } else {
                HomeAppBar(
                    title = "Recents",
                    actionIcon = Icons.Outlined.BookmarkAdd,
                    actionLabel = "Add bookmark",
                    onClickActionButton = onNavigateToAddNew,
                    onClickMenuButton = onOpenDrawer
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { TasselSnackbar(it) }
        }
    ) { padding ->
        BackHandler(
            enabled =
                recentScreenState.isSelectionMode || searchScreenState.showSearchResults
        ) {
            // One Back does one thing: it ends a selection first, then leaves Search.
            if (recentScreenState.isSelectionMode) {
                onEvent(RecentsEvent.ClearSelection)
            } else {
                onEvent(RecentsEvent.ShowSearchResults(false))
            }
        }

        val deleted = recentScreenState.deletedBookmarks
        // Keyed on the ids, so one deletion shows one snackbar however often the screen recomposes.
        LaunchedEffect(deleted.map { it.id }) {
            if (deleted.isEmpty()) return@LaunchedEffect
            val message = if (deleted.size == 1) {
                "Deleted “${bookmarkRowTitle(deleted.first()).text}”"
            } else {
                "Deleted ${deleted.size} bookmarks"
            }
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) onUndoDelete(deleted)
            onDeleteSnackbarDone(deleted)
        }

        val lastMove = recentScreenState.lastMove
        // Keyed on the move's id, so one move shows one snackbar.
        LaunchedEffect(lastMove?.id) {
            if (lastMove == null) return@LaunchedEffect
            val result = snackbarHostState.showSnackbar(
                message = FolderSheetCopy.moved(lastMove),
                actionLabel = FolderSheetCopy.UNDO,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                onUndoMove(lastMove)
            } else {
                onMoveSnackbarDone()
            }
        }

        val undoFallback = recentScreenState.undoFallback
        LaunchedEffect(undoFallback?.id) {
            if (undoFallback == null) return@LaunchedEffect
            snackbarHostState.showSnackbar(FolderSheetCopy.undoFellBack(undoFallback.count))
        }

        RecentScreenContent(
            modifier = Modifier.padding(padding),
            bookmarks = bookmarks,
            deleteAction = { onDeleteBookmarks(listOf(it.id)) },
            recentScreenState = recentScreenState,
            searchScreenState = searchScreenState,
            onEvent = onEvent,
            smartCollections = smartCollections,
            onCollectionClick = onCollectionClick,
            onBookmarkOpen = onBookmarkOpen,
            onAddBookmark = onNavigateToAddNew,
            onEditBookmark = onEditBookmark
        )
    }
}

@Composable
fun RecentScreenContent(
    bookmarks: LazyPagingItems<Bookmark>,
    modifier: Modifier = Modifier,
    deleteAction: (Bookmark) -> Unit = {},
    recentScreenState: RecentScreenState = RecentScreenState(),
    searchScreenState: SearchScreenState = SearchScreenState(),
    onEvent: (RecentsEvent) -> Unit = {},
    smartCollections: List<SmartCollectionWithCount> = emptyList(),
    onCollectionClick: (SmartCollection) -> Unit = {},
    onBookmarkOpen: (Bookmark) -> Unit = {},
    onAddBookmark: () -> Unit = {},
    onEditBookmark: (Long) -> Unit = {}
) {
    AnimatedContent(
        targetState = searchScreenState.showSearchResults,
        modifier = modifier
    ) { searchOpen ->
        if (searchOpen) {
            SearchScreenContent(
                state = searchScreenState,
                selection = recentScreenState,
                onEvent = onEvent,
                modifier = Modifier.fillMaxSize(),
                smartCollections = smartCollections,
                onCollectionClick = onCollectionClick,
                onBookmarkOpen = onBookmarkOpen,
                onDelete = deleteAction,
                onEditBookmark = onEditBookmark
            )
        } else {
            RecentBookmarks(
                bookmarks,
                deleteAction,
                recentScreenState,
                onEvent,
                smartCollections,
                onCollectionClick,
                onBookmarkOpen,
                onAddBookmark,
                onEditBookmark
            )
        }
    }
}

@Composable
private fun RecentBookmarks(
    bookmarks: LazyPagingItems<Bookmark>,
    deleteAction: (Bookmark) -> Unit,
    recentScreenState: RecentScreenState,
    onEvent: (RecentsEvent) -> Unit,
    smartCollections: List<SmartCollectionWithCount>,
    onCollectionClick: (SmartCollection) -> Unit,
    onBookmarkOpen: (Bookmark) -> Unit,
    onAddBookmark: () -> Unit,
    onEditBookmark: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val refresh = bookmarks.loadState.refresh
    val gutter = Modifier.padding(horizontal = DesignTokens.Space.gutter)

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "search", contentType = "search") {
            SearchBlock(
                SearchScreenState(),
                onEvent,
                smartCollections,
                onCollectionClick,
                onOpen = { onEvent(RecentsEvent.ShowSearchResults(true)) }
            )
        }

        if (refresh is LoadState.Error) {
            item(key = "error", contentType = "notice") {
                Notice(
                    title = "Couldn’t load your bookmarks",
                    tone = NoticeTone.Error,
                    body = "The bookmarks on this phone are safe.",
                    actionLabel = "Try again",
                    onAction = { bookmarks.retry() },
                    modifier = Modifier.padding(top = DesignTokens.Space.space4)
                )
            }
        }

        when {
            bookmarks.itemCount > 0 -> items(
                count = bookmarks.itemCount,
                key = bookmarks.itemKey { it.id },
                contentType = bookmarks.itemContentType { "bookmark" }
            ) { index ->
                val bookmark = bookmarks[index]
                if (bookmark == null) {
                    SkeletonRow(gutter)
                    return@items
                }
                val isSelected = recentScreenState.selectedBookmarks.contains(bookmark.id)
                val selectionMode = recentScreenState.isSelectionMode
                val edit = { onEditBookmark(bookmark.id) }
                val delete: () -> Unit = { scope.launch(Dispatchers.IO) { deleteAction(bookmark) } }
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
                        onClick = {
                            if (recentScreenState.isSelectionMode) {
                                onEvent(RecentsEvent.SelectBookmark(bookmark.id, isSelected))
                            } else {
                                onBookmarkOpen(bookmark)
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, bookmark.rawUrl.toUri())
                                )
                            }
                        },
                        onLongPress = {
                            if (!recentScreenState.isSelectionMode) {
                                onEvent(RecentsEvent.ToggleSelectionMode)
                                onEvent(RecentsEvent.SelectBookmark(bookmark.id, false))
                            }
                        }
                    )
                }
            }

            refresh is LoadState.Loading -> item(key = "loading", contentType = "loading") {
                Column(gutter.semantics { contentDescription = "Loading" }) {
                    repeat(LOADING_ROWS) { SkeletonRow() }
                }
            }

            // The notice above says the list failed; an empty state would say there is nothing.
            refresh is LoadState.Error -> Unit

            else -> item(key = "empty", contentType = "empty") {
                EmptyBookmarkFolder(modifier = gutter, onAddBookmark = onAddBookmark)
            }
        }
    }
}

/**
 * The search pill and the collection chips, over one ink rule inside the gutter. [TasselSearchBar]
 * says what [onClear], [focusRequester] and [onOpen] make of the pill.
 */
@Composable
internal fun SearchBlock(
    searchScreenState: SearchScreenState,
    onEvent: (RecentsEvent) -> Unit,
    smartCollections: List<SmartCollectionWithCount>,
    onCollectionClick: (SmartCollection) -> Unit,
    onClear: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onOpen: (() -> Unit)? = null
) {
    val gutter = PaddingValues(horizontal = DesignTokens.Space.gutter)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = DesignTokens.Space.space5),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space4)
    ) {
        TasselSearchBar(
            searchScreenState = searchScreenState,
            onEvent = onEvent,
            modifier = Modifier.padding(gutter),
            onClear = onClear,
            focusRequester = focusRequester,
            onOpen = onOpen
        )
        // The chips scroll under the gutter to the screen's edge.
        SmartCollectionsSection(
            collections = smartCollections,
            onCollectionClick = onCollectionClick,
            contentPadding = gutter
        )
        Hairline(Modifier.padding(gutter))
    }
}

/** How many skeleton rows fill the first screen while Recents loads. */
private const val LOADING_ROWS = 8

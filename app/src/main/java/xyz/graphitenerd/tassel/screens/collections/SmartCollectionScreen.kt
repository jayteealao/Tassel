package xyz.graphitenerd.tassel.screens.collections

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.core.net.toUri
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.EmptyBookmarkFolder
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.NestedTopBar
import xyz.graphitenerd.tassel.ui.SelectionTopBar
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.bookmarkRowTitle
import xyz.graphitenerd.tassel.ui.components.Notice
import xyz.graphitenerd.tassel.ui.components.NoticeTone
import xyz.graphitenerd.tassel.ui.components.SkeletonRow
import xyz.graphitenerd.tassel.ui.components.TasselSnackbar
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetEvents
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState
import xyz.graphitenerd.tassel.ui.rowSwipeActions
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * One smart collection: its title in a nested bar, its count as the section label, then its
 * bookmarks as the flat rows of Recents. A long press selects the row and shows the selection bar,
 * whose "Clear selection" (or Back) ends the selection; from there the rows move to a folder or
 * are deleted with an undo. Skeleton rows show while it loads, a notice when it fails, and words of
 * its own when it is empty.
 */
@Composable
fun SmartCollectionScreen(
    collection: SmartCollection,
    bookmarks: LazyPagingItems<Bookmark>,
    state: SmartCollectionUiState,
    onEvent: (CollectionEvent) -> Unit,
    onBackClick: () -> Unit,
    count: Int? = null,
    deleteAction: (Bookmark) -> Unit = {},
    onDeleteSelected: (List<Long>) -> Unit = {},
    onUndoDelete: (List<Bookmark>) -> Unit = {},
    onDeleteSnackbarDone: (List<Bookmark>) -> Unit = {},
    folderSheetState: FolderSheetUiState = FolderSheetUiState(),
    folderSheetEvents: FolderSheetEvents = FolderSheetEvents(),
    onMoveSelected: (List<Long>) -> Unit = {},
    onConfirmMove: (List<Long>) -> Unit = {},
    onBookmarkOpen: (Bookmark) -> Unit = {},
    onAddBookmark: () -> Unit = {},
    onEditBookmark: (Long) -> Unit = {}
) {
    val colors = tasselColors()
    val selected = state.selectedBookmarks.toList()
    val snackbarHostState = remember { SnackbarHostState() }

    FolderBottomSheet(
        state = folderSheetState,
        events = folderSheetEvents,
        onConfirm = { onConfirmMove(selected) }
    )
    BackHandler(enabled = state.isSelectionMode) { onEvent(CollectionEvent.ClearSelection) }

    val deleted = state.deletedBookmarks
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

    Scaffold(
        containerColor = colors.ground,
        // The app frame keeps the content clear of the system bars already.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            if (state.isSelectionMode) {
                SelectionTopBar(
                    selectedCount = selected.size,
                    onCloseSelection = { onEvent(CollectionEvent.ClearSelection) },
                    onDelete = { onDeleteSelected(selected) },
                    onMoveToFolder = { onMoveSelected(selected) }
                )
            } else {
                NestedTopBar(title = collection.title, onBack = onBackClick)
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { TasselSnackbar(it) }
        }
    ) { padding ->
        CollectionList(
            collection = collection,
            bookmarks = bookmarks,
            state = state,
            count = count,
            onEvent = onEvent,
            deleteAction = deleteAction,
            onBookmarkOpen = onBookmarkOpen,
            onAddBookmark = onAddBookmark,
            onEditBookmark = onEditBookmark,
            modifier = Modifier.padding(padding)
        )
    }
}

@Composable
private fun CollectionList(
    collection: SmartCollection,
    bookmarks: LazyPagingItems<Bookmark>,
    state: SmartCollectionUiState,
    count: Int?,
    onEvent: (CollectionEvent) -> Unit,
    deleteAction: (Bookmark) -> Unit,
    onBookmarkOpen: (Bookmark) -> Unit,
    onAddBookmark: () -> Unit,
    onEditBookmark: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val refresh = bookmarks.loadState.refresh

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = DesignTokens.Space.gutter)
    ) {
        // An empty collection shows its own empty title, so no "0 …" line sits above it.
        if (count != 0) {
            item(key = "label", contentType = "label") {
                Text(
                    text = count?.let { collection.countLine(it) } ?: collection.countLabel,
                    color = tasselColors().text,
                    fontSize = DesignTokens.Type.textMd,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(
                            top = DesignTokens.Space.space5,
                            bottom = DesignTokens.Space.space2
                        )
                        .semantics { heading() }
                )
            }
        }

        if (refresh is LoadState.Error) {
            item(key = "error", contentType = "notice") {
                Notice(
                    title = "Couldn’t load this collection",
                    tone = NoticeTone.Error,
                    body = "The bookmarks on this phone are safe.",
                    actionLabel = "Try again",
                    onAction = { bookmarks.retry() }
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
                    SkeletonRow()
                    return@items
                }
                val isSelected = state.selectedBookmarks.contains(bookmark.id)
                val selectionMode = state.isSelectionMode
                val edit = { onEditBookmark(bookmark.id) }
                val delete: () -> Unit = { scope.launch { deleteAction(bookmark) } }
                SwipeBox(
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
                            if (state.isSelectionMode) {
                                onEvent(CollectionEvent.SelectBookmark(bookmark.id, isSelected))
                            } else {
                                onBookmarkOpen(bookmark)
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, bookmark.rawUrl.toUri())
                                )
                            }
                        },
                        onLongPress = { onEvent(CollectionEvent.EnterSelection(bookmark.id)) }
                    )
                }
            }

            refresh is LoadState.Loading -> item(key = "loading", contentType = "loading") {
                Column(Modifier.semantics { contentDescription = "Loading" }) {
                    repeat(COLLECTION_LOADING_ROWS) { SkeletonRow() }
                }
            }

            // The notice above says the list failed; an empty state would say there is nothing.
            refresh is LoadState.Error -> Unit

            else -> item(key = "empty", contentType = "empty") {
                EmptyBookmarkFolder(
                    title = collection.emptyTitle,
                    body = collection.emptyBody,
                    icon = collection.icon,
                    actionLabel = "Add bookmark",
                    onAddBookmark = onAddBookmark
                )
            }
        }
    }
}

/** How many skeleton rows fill the first screen while a collection loads. */
private const val COLLECTION_LOADING_ROWS = 7

package xyz.graphitenerd.tassel.screens.folders

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.BarIconButton
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.EmptyBookmarkFolder
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.FolderCard
import xyz.graphitenerd.tassel.ui.HomeAppBar
import xyz.graphitenerd.tassel.ui.NestedTopBar
import xyz.graphitenerd.tassel.ui.SelectionTopBar
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.rowSwipeActions
import xyz.graphitenerd.tassel.ui.bookmarkRowTitle
import xyz.graphitenerd.tassel.ui.components.Breadcrumb
import xyz.graphitenerd.tassel.ui.components.Notice
import xyz.graphitenerd.tassel.ui.components.NoticeTone
import xyz.graphitenerd.tassel.ui.components.SkeletonRow
import xyz.graphitenerd.tassel.ui.components.TasselSnackbar
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetEvents
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord
import xyz.graphitenerd.tassel.ui.foldersheet.UndoFallback
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/**
 * One level of Folders, drawn from its ViewModel. [onOpenFolder] opens a subfolder; a crumb and Up
 * call [onNavigateToFolder] with the path's folder ids and the folder to go to.
 */
@Composable
fun FolderScreen(
    VM: FolderViewModel,
    onOpenFolder: (Long) -> Unit = {},
    onAddBookmark: (Long) -> Unit = {},
    onNavigateToFolder: (path: List<Long>, target: Long) -> Unit = { _, _ -> },
    onOpenDrawer: () -> Unit = {},
    onEditBookmark: (Long) -> Unit = {}
) {
    val listState by VM.listState.collectAsStateWithLifecycle()
    val selection by VM.selection
    val folderSheetState by VM.folderSheet.state.collectAsStateWithLifecycle()
    val createdMessage by VM.snackbarMessage.collectAsStateWithLifecycle()
    val deletedBookmark by VM.deletedBookmark.collectAsStateWithLifecycle()
    val deletedFolders by VM.deletedFolders.collectAsStateWithLifecycle()
    val deletedBookmarks by VM.deletedBookmarks.collectAsStateWithLifecycle()
    val lastMove by VM.lastMove.collectAsStateWithLifecycle()
    val undoFallback by VM.undoFallback.collectAsStateWithLifecycle()

    FolderScreenContent(
        state = listState,
        selection = selection,
        folderSheetState = folderSheetState,
        folderSheetEvents = VM.folderSheet.events,
        createdMessage = createdMessage,
        deletedBookmark = deletedBookmark,
        deletedItemIds = deletedFolders.map { it.folder.id } + deletedBookmarks.map { it.id },
        lastMove = lastMove,
        undoFallback = undoFallback,
        onEvent = VM::onEvent,
        onOpenFolder = onOpenFolder,
        onNavigateToFolder = onNavigateToFolder,
        onOpenDrawer = onOpenDrawer,
        onNewFolder = VM::openCreateSheet,
        onAddBookmark = onAddBookmark,
        onRetry = VM::retry,
        onSelectAll = VM::selectAllInCurrentFolder,
        onDeleteSelected = VM::deleteSelectedItems,
        onMoveSelected = {
            VM.openMoveSheet(
                bookmarkIds = selection.bookmarks,
                fromLabel = listState.here.label,
                folderIds = selection.folders.toSet()
            )
        },
        onConfirmMove = VM::moveSelectedItems,
        onDeleteBookmark = VM::deleteBookmark,
        onEditBookmark = onEditBookmark,
        onUndoDeleteBookmark = VM::addBookmark,
        onUndoDelete = VM::undoDelete,
        onUndoMove = VM::undoMove,
        onMoveSnackbarDone = VM::moveSnackbarDone,
        onCreatedShown = VM::clearSnackbarMessage
    )
}

/**
 * Folders as plain data and callbacks: the bar (home, nested or selection), the path from Home,
 * then the subfolders and the folder's bookmarks, or its loading, failed or empty state.
 */
@Composable
fun FolderScreenContent(
    state: FolderListUi,
    modifier: Modifier = Modifier,
    selection: FolderSelection = FolderSelection(),
    folderSheetState: FolderSheetUiState = FolderSheetUiState(),
    folderSheetEvents: FolderSheetEvents = FolderSheetEvents(),
    createdMessage: String? = null,
    deletedBookmark: Bookmark? = null,
    deletedItemIds: List<Long> = emptyList(),
    lastMove: MoveRecord? = null,
    undoFallback: UndoFallback? = null,
    onEvent: (FolderEvent) -> Unit = {},
    onOpenFolder: (Long) -> Unit = {},
    onNavigateToFolder: (path: List<Long>, target: Long) -> Unit = { _, _ -> },
    onOpenDrawer: () -> Unit = {},
    onNewFolder: () -> Unit = {},
    onAddBookmark: (Long) -> Unit = {},
    onRetry: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    onMoveSelected: () -> Unit = {},
    onConfirmMove: () -> Unit = {},
    onDeleteBookmark: (Bookmark) -> Unit = {},
    onEditBookmark: (Long) -> Unit = {},
    onUndoDeleteBookmark: (Bookmark) -> Unit = {},
    onUndoDelete: () -> Unit = {},
    onUndoMove: (MoveRecord) -> Unit = {},
    onMoveSnackbarDone: () -> Unit = {},
    onCreatedShown: () -> Unit = {}
) {
    val colors = tasselColors()
    val snackbarHostState = remember { SnackbarHostState() }
    val here = state.here
    val parent = state.parent
    val pathIds = state.path.map { it.id }
    val goUp: () -> Unit = { if (parent != null) onNavigateToFolder(pathIds, parent.id) }

    // One Back ends a selection first; otherwise system back pops one folder, the same as Up.
    BackHandler(enabled = selection.isSelectionMode) { onEvent(FolderEvent.ClearSelection) }

    LaunchedEffect(createdMessage) {
        if (createdMessage == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(createdMessage)
        onCreatedShown()
    }

    // Keyed on the id, so one swipe shows one snackbar however often the screen recomposes.
    LaunchedEffect(deletedBookmark?.id) {
        val bookmark = deletedBookmark ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "Deleted “${bookmarkRowTitle(bookmark).text}”",
            actionLabel = FolderSheetCopy.UNDO,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) onUndoDeleteBookmark(bookmark)
    }

    LaunchedEffect(deletedItemIds) {
        if (deletedItemIds.isEmpty()) return@LaunchedEffect
        val count = deletedItemIds.size
        val result = snackbarHostState.showSnackbar(
            message = if (count == 1) "Deleted 1 item" else "Deleted $count items",
            actionLabel = FolderSheetCopy.UNDO,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) onUndoDelete()
    }

    // Keyed on the move's id, so one move shows one snackbar.
    LaunchedEffect(lastMove?.id) {
        val move = lastMove ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = FolderSheetCopy.moved(move),
            actionLabel = FolderSheetCopy.UNDO,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) onUndoMove(move) else onMoveSnackbarDone()
    }

    LaunchedEffect(undoFallback?.id) {
        val fallback = undoFallback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(FolderSheetCopy.undoFellBack(fallback.count))
    }

    FolderBottomSheet(
        state = folderSheetState,
        events = folderSheetEvents,
        onConfirm = onConfirmMove
    )
    Scaffold(
        modifier = modifier,
        containerColor = colors.ground,
        // The app frame keeps the content clear of the system bars already.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            when {
                selection.isSelectionMode -> SelectionTopBar(
                    selectedCount = selection.folders.size + selection.bookmarks.size,
                    onCloseSelection = { onEvent(FolderEvent.ClearSelection) },
                    onDelete = onDeleteSelected,
                    onMoveToFolder = onMoveSelected,
                    onSelectAll = onSelectAll
                )

                parent == null -> HomeAppBar(
                    title = "Folders",
                    actionIcon = Icons.Outlined.CreateNewFolder,
                    actionLabel = FolderSheetCopy.newFolderIn(here.label),
                    onClickActionButton = onNewFolder,
                    onClickMenuButton = onOpenDrawer,
                    secondaryIcon = Icons.Outlined.BookmarkAdd,
                    secondaryLabel = ADD_BOOKMARK,
                    onClickSecondary = { onAddBookmark(here.id) }
                )

                else -> NestedTopBar(
                    title = here.label,
                    onBack = goUp,
                    backLabel = FolderSheetCopy.backTo(parent.label),
                    actions = {
                        BarIconButton(Icons.Outlined.BookmarkAdd, ADD_BOOKMARK) {
                            onAddBookmark(here.id)
                        }
                        BarIconButton(
                            Icons.Outlined.CreateNewFolder,
                            FolderSheetCopy.newFolderIn(here.label),
                            onNewFolder
                        )
                    }
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { TasselSnackbar(it) }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Breadcrumb(
                crumbs = state.path,
                onCrumb = { onNavigateToFolder(pathIds, it) },
                modifier = Modifier
                    .semantics { contentDescription = FolderSheetCopy.FOLDER_PATH }
                    .padding(vertical = DesignTokens.Space.space2)
            )
            FolderList(
                state = state,
                selection = selection,
                onEvent = onEvent,
                onOpenFolder = onOpenFolder,
                onNewFolder = onNewFolder,
                onAddBookmark = onAddBookmark,
                onRetry = onRetry,
                onDeleteBookmark = onDeleteBookmark,
                onEditBookmark = onEditBookmark
            )
        }
    }
}

@Composable
private fun FolderList(
    state: FolderListUi,
    selection: FolderSelection,
    onEvent: (FolderEvent) -> Unit,
    onOpenFolder: (Long) -> Unit,
    onNewFolder: () -> Unit,
    onAddBookmark: (Long) -> Unit,
    onRetry: () -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onEditBookmark: (Long) -> Unit
) {
    val context = LocalContext.current
    val here = state.here
    val gutter = Modifier.padding(horizontal = DesignTokens.Space.gutter)
    LazyColumn(state = rememberLazyListState(), modifier = Modifier.fillMaxSize()) {
        if (state.error) {
            item(key = "error", contentType = "notice") {
                Notice(
                    title = FolderSheetCopy.LOAD_FAILED_TITLE,
                    body = FolderSheetCopy.LOAD_FAILED_BODY,
                    tone = NoticeTone.Error,
                    actionLabel = FolderSheetCopy.TRY_AGAIN,
                    onAction = onRetry,
                    modifier = Modifier.padding(vertical = DesignTokens.Space.space2)
                )
            }
        }

        if (state.loading) {
            item(key = "loading", contentType = "loading") {
                Column(gutter.semantics { contentDescription = FolderSheetCopy.LOADING }) {
                    repeat(LOADING_ROWS) { SkeletonRow() }
                    SectionLabel(FolderSheetCopy.bookmarksIn(here.label))
                    repeat(LOADING_ROWS) { SkeletonRow() }
                }
            }
            return@LazyColumn
        }

        if (state.isEmpty) {
            item(key = "empty", contentType = "empty") {
                EmptyBookmarkFolder(
                    modifier = gutter,
                    title = FolderSheetCopy.foldersEmptyTitle(here),
                    body = FolderSheetCopy.foldersEmptyBody(here),
                    icon = Icons.Outlined.CreateNewFolder,
                    actionLabel = FolderSheetCopy.NEW_FOLDER,
                    actionIcon = Icons.Outlined.CreateNewFolder,
                    onAddBookmark = onNewFolder,
                    secondaryActionLabel = ADD_BOOKMARK,
                    secondaryActionIcon = Icons.Outlined.BookmarkAdd,
                    onSecondaryAction = { onAddBookmark(here.id) }
                )
            }
            return@LazyColumn
        }

        items(state.rows, key = { "f" + it.id }, contentType = { "folder" }) { row ->
            FolderCard(
                row = row,
                modifier = gutter,
                isSelected = row.id in selection.folders,
                selectionEnabled = selection.isSelectionMode,
                onClick = { onOpenFolder(row.id) },
                onLongPress = {
                    onEvent(FolderEvent.EnterSelectionMode)
                    onEvent(FolderEvent.ToggleFolder(row.id))
                }
            )
        }

        if (state.bookmarks.isNotEmpty()) {
            item(key = "bookmarks-label", contentType = "label") {
                SectionLabel(
                    FolderSheetCopy.bookmarksIn(here.label, state.bookmarks.size),
                    gutter
                )
            }
        }

        items(state.bookmarks, key = { "b" + it.id }, contentType = { "bookmark" }) { bookmark ->
            val isSelected = bookmark.id in selection.bookmarks
            val selectionMode = selection.isSelectionMode
            val edit = { onEditBookmark(bookmark.id) }
            val delete = { onDeleteBookmark(bookmark) }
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
                        if (selection.isSelectionMode) {
                            onEvent(FolderEvent.ToggleBookmark(bookmark.id))
                        } else {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, bookmark.rawUrl.toUri())
                            )
                        }
                    },
                    onLongPress = {
                        onEvent(FolderEvent.EnterSelectionMode)
                        onEvent(FolderEvent.ToggleBookmark(bookmark.id))
                    }
                )
            }
        }
    }
}

/** "Bookmarks in Home · 564" above a folder's bookmarks. */
@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = tasselColors().text,
        fontSize = DesignTokens.Type.textMd,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .padding(top = DesignTokens.Space.space5, bottom = DesignTokens.Space.space2)
    )
}

private const val ADD_BOOKMARK = "Add bookmark"

/** How many skeleton rows stand for the folders, and again for the bookmarks, while they load. */
private const val LOADING_ROWS = 4

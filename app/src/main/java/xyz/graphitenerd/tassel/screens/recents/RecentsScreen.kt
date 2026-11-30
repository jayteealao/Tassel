package xyz.graphitenerd.tassel.screens.recents

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.Divider
import androidx.compose.material.Scaffold
import androidx.compose.material.ScaffoldState
import androidx.compose.material.Snackbar
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarResult
import androidx.compose.material.rememberScaffoldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.EmptyBookmarkFolder
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.HomeAppBar
import xyz.graphitenerd.tassel.ui.SearchContent
import xyz.graphitenerd.tassel.ui.SelectionTopBar
import xyz.graphitenerd.tassel.ui.SmartCollectionsSection
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.TasselSearchBar
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetEvents
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState

@SuppressLint("UnusedMaterialScaffoldPaddingParameter", "UnusedBoxWithConstraintsScope")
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
    smartCollections: List<SmartCollectionWithCount> = emptyList(),
    onCollectionClick: (SmartCollection) -> Unit = {},
    onBookmarkOpen: (Bookmark) -> Unit = {},
    scaffoldState: ScaffoldState = rememberScaffoldState(),
    onOpenDrawer: () -> Unit = {},
    onNavigateToAddNew: () -> Unit = {}
) {
    val selected = recentScreenState.selectedBookmarks
    FolderBottomSheet(
        state = folderSheetState,
        events = folderSheetEvents,
        onConfirm = { onConfirmMove(selected) }
    )
    Scaffold(
        scaffoldState = scaffoldState,
        topBar = {
            if (recentScreenState.isSelectionMode) {
                SelectionTopBar(
                    selectedCount = recentScreenState.selectedBookmarks.size,
                    onCloseSelection = { onEvent(RecentsEvent.ClearSelection) },
                    onDelete = { onDeleteBookmarks(recentScreenState.selectedBookmarks) },
                    onMoveToFolder = { onMoveSelected(selected) },
                    onSelectAll = { onEvent(RecentsEvent.SelectAll) }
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
        snackbarHost = { snackbarHostState ->
            SnackbarHost(hostState = snackbarHostState) {
                Snackbar(
                    modifier = Modifier.padding(bottom = 96.dp),
                    snackbarData = it
                )
            }
        }
    ) {
        BackHandler(
            enabled =
                recentScreenState.isSelectionMode || searchScreenState.showSearchResults
        ) {
            if (searchScreenState.showSearchResults) {
                onEvent(RecentsEvent.ShowSearchResults(false))
            }
            if (recentScreenState.isSelectionMode) {
                onEvent(RecentsEvent.ClearSelection)
            }
        }

        LaunchedEffect(recentScreenState.deletedBookmarks) {
            var result: SnackbarResult? = null
            if (recentScreenState.deletedBookmarks.isNotEmpty()) {
                result = scaffoldState.snackbarHostState.showSnackbar("Bookmark Deleted", "UNDO")
            }
            if (result == SnackbarResult.ActionPerformed) {
                withContext(Dispatchers.IO) {
                    onUndoDelete(recentScreenState.deletedBookmarks)
                }
            }
        }

        RecentScreenContent(
            bookmarks = bookmarks,
            deleteAction = { onDeleteBookmarks(listOf(it.id)) },
            recentScreenState = recentScreenState,
            searchScreenState = searchScreenState,
            onEvent = onEvent,
            smartCollections = smartCollections,
            onCollectionClick = onCollectionClick,
            onBookmarkOpen = onBookmarkOpen
        )
    }
}

@Composable
fun RecentScreenContent(
    bookmarks: LazyPagingItems<Bookmark>,
    deleteAction: (Bookmark) -> Unit = {},
    recentScreenState: RecentScreenState = RecentScreenState(),
    searchScreenState: SearchScreenState = SearchScreenState(),
    onEvent: (RecentsEvent) -> Unit = {},
    smartCollections: List<SmartCollectionWithCount> = emptyList(),
    onCollectionClick: (SmartCollection) -> Unit = {},
    onBookmarkOpen: (Bookmark) -> Unit = {}
) {
//    if (bookmarks.itemCount == 0) {
//        EmptyBookmarkFolder()
//    } else if (searchScreenState.showSearchResults){
//        SearchContent(modifier = Modifier.fillMaxSize(), bookmarks = searchScreenState.searchResults)
//    } else {
//        RecentBookmarks(bookmarks, deleteAction, recentScreenState, folderSelectionState, searchScreenState)
//    }

    AnimatedContent(
        targetState = recentScreenState.screenState
    ) { targetState ->
        when (targetState) {
            ScreenState.EMPTY -> EmptyBookmarkFolder()

            ScreenState.RECENT -> RecentBookmarks(
                bookmarks,
                deleteAction,
                recentScreenState,
                searchScreenState,
                onEvent,
                smartCollections,
                onCollectionClick,
                onBookmarkOpen
            )

            ScreenState.SEARCH -> SearchContent(
                modifier = Modifier.fillMaxSize(),
                searchScreenState = searchScreenState,
                onEvent = onEvent,
                bookmarks = searchScreenState.searchResults
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentBookmarks(
    bookmarks: LazyPagingItems<Bookmark>,
    deleteAction: (Bookmark) -> Unit = {},
    recentScreenState: RecentScreenState,
    searchScreenState: SearchScreenState,
    onEvent: (RecentsEvent) -> Unit,
    smartCollections: List<SmartCollectionWithCount> = emptyList(),
    onCollectionClick: (SmartCollection) -> Unit = {},
    onBookmarkOpen: (Bookmark) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LazyColumn(
        contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 78.dp)
    ) {
        item {
            Divider(
                color = tasselColors().hairline
            )
            Spacer(modifier = Modifier.height(20.dp))
            TasselSearchBar(searchScreenState, onEvent)
            Spacer(modifier = Modifier.height(20.dp))
            Divider(
                color = tasselColors().hairline
            )
        }

        // Smart Collections Section - always show if we have bookmarks
        item {
            SmartCollectionsSection(
                collections = smartCollections,
                onCollectionClick = onCollectionClick,
                compactMode = true
            )
        }

        items(
            count = bookmarks.itemCount,
            key = bookmarks.itemKey { it.id },
            contentType = { "bookmark" }
        ) { index ->

            val bookmark = bookmarks[index]!!
            val isSelected = recentScreenState.selectedBookmarks.contains(bookmark.id)

            SwipeBox(
                modifier = Modifier
                    .wrapContentHeight(),
                onDelete = {
                    scope.launch(Dispatchers.IO) {
                        deleteAction(bookmark)
                    }
                },
                onEdit = {}
            ) {
                BookmarkCard(
                    bookmark = bookmark,
                    isSelected = isSelected,
                    selectionEnabled = recentScreenState.isSelectionMode,
                    onClick = {
                        if (recentScreenState.isSelectionMode) {
                            onEvent(RecentsEvent.SelectBookmark(bookmark.id, isSelected))
                        } else {
                            onBookmarkOpen(bookmark)
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                data = Uri.parse(bookmark.rawUrl)
                            }
                            context.startActivity(intent)
                        }
                    },
                    onLongPress = {
                        if (!recentScreenState.isSelectionMode) {
                            onEvent(RecentsEvent.ToggleSelectionMode)
                            onEvent(RecentsEvent.SelectBookmark(bookmark.id, false))
                        }
                    }
                )
                Divider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    color = tasselColors().hairline
                )
            }
        }
    }
}

@Preview
@Composable
fun previewBS() {
    val sampleBookmark = MutableList(10) {
        Bookmark(
            title = "Compose layout basics  |  Jetpack Compose  |  Android Developers",
            rawUrl = "https://developer.android.com/reference/kotlin/androidx/compose/ui/Modifier",
            favIcon = "https://www.gstatic.com/devrel-devsite/prod/v84e6f6a61298bbae5bb110" +
                "c196e834c7f21fe3fb34e722925433ddb936d280c9/android/images/favicon.png"
        )
    }
//    val uiState = BookmarkUiState(isEmpty = false, bookmarks = MutableStateFlow(PagingData.from(sampleBookmark)))
//    RecentsScreen(uiState)
}

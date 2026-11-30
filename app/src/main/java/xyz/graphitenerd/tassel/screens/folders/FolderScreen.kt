package xyz.graphitenerd.tassel.screens.folders

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Divider
import androidx.compose.material.Scaffold
import androidx.compose.material.Snackbar
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarResult
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.rememberScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.FolderCard
import xyz.graphitenerd.tassel.ui.HomeAppBar
import xyz.graphitenerd.tassel.ui.SelectionTopBar
import xyz.graphitenerd.tassel.ui.SwipeBox
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy

@SuppressLint("UnusedMaterialScaffoldPaddingParameter")
@Composable
fun FolderScreen(
    VM: FolderViewModel,
    onAddBookmark: (Long) -> Unit = {},
) {
    val lazyListState = rememberLazyListState()
    val folders by VM.folders.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)
    val bookmarks by VM.bookmarks.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle, initialValue = emptyList())
    val currentFolder by VM.currentFolder.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)

    // Multiselect state
    val selectedFolders by VM.selectedFolders.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)
    val selectedBookmarks by VM.selectedBookmarks.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)
    val isSelectionMode by VM.isSelectionMode.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)
    val deletedFolders by VM.deletedFolders.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)
    val deletedBookmarks by VM.deletedBookmarks.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)

    val folderSheetState by VM.folderSheet.state.collectAsStateWithLifecycle()
    val snackbarMessage by VM.snackbarMessage.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val scaffoldState = rememberScaffoldState()
    val context = LocalContext.current

    val snackbarState by VM.deletedBookmark.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)

    // BackHandler for folder navigation (only when not in selection mode)
    BackHandler(currentFolder?.parentId != null && currentFolder?.id != 1L && !isSelectionMode) {
        currentFolder?.parentId?.let { VM.refreshScreen(it) }
    }

    // BackHandler for selection mode
    BackHandler(enabled = isSelectionMode) {
        VM.clearAllSelections()
    }

    // Handle snackbar for folder creation
    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            scaffoldState.snackbarHostState.showSnackbar(snackbarMessage!!)
            VM.clearSnackbarMessage()
        }
    }

    FolderBottomSheet(
        state = folderSheetState,
        events = VM.folderSheet.events,
        onConfirm = { VM.moveSelectedItems() },
    )
    Scaffold(
        scaffoldState = scaffoldState,
        topBar = {
            if (isSelectionMode) {
                SelectionTopBar(
                    selectedCount = selectedFolders.size + selectedBookmarks.size,
                    onCloseSelection = { VM.clearAllSelections() },
                    onDelete = { VM.deleteSelectedItems() },
                    onMoveToFolder = {
                        VM.openMoveSheet(
                            bookmarkIds = selectedBookmarks,
                            fromLabel = FolderSheetCopy.displayName(currentFolder?.id ?: 1L, currentFolder?.name.orEmpty()),
                            folderIds = selectedFolders.toSet(),
                        )
                    },
                    onSelectAll = { VM.selectAllInCurrentFolder() }
                )
            } else {
                Column() {
                    HomeAppBar(
                        actionIcon = rememberVectorPainter(image = Icons.Outlined.CreateNewFolder),
                        actionLabel = "New folder in " + FolderSheetCopy.displayName(
                            currentFolder?.id ?: 1L,
                            currentFolder?.name.orEmpty(),
                        ),
                        secondaryIcon = rememberVectorPainter(image = Icons.Outlined.BookmarkAdd),
                        secondaryLabel = "Add bookmark",
                        onClickSecondary = { onAddBookmark(VM.currentFolderId) },
                        onClickActionButton = {
                            VM.openCreateSheet()
                        }
                    )
                    Divider(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        color = Color.Black
                    )
                }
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
        LaunchedEffect(snackbarState) {
            var result: SnackbarResult? = null
            if (snackbarState != null) {
                result = scaffoldState.snackbarHostState.showSnackbar("Bookmark Deleted", "UNDO")
            }
            if (result == SnackbarResult.ActionPerformed) {
                withContext(Dispatchers.IO) {
                    VM.addBookmark(snackbarState!!)
                }
            }
        }

        // Snackbar for multiselect undo
        LaunchedEffect(deletedFolders, deletedBookmarks) {
            if (deletedFolders.isNotEmpty() || deletedBookmarks.isNotEmpty()) {
                val message = "${deletedFolders.size + deletedBookmarks.size} items deleted"
                val result = scaffoldState.snackbarHostState.showSnackbar(message, "UNDO")
                if (result == SnackbarResult.ActionPerformed) {
                    VM.undoDelete()
                }
            }
        }

        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 78.dp)
        ) {
            // Folders with multiselect support
            items(
                count = folders.size,
                key = { folders[it].id },
                contentType = { "folder" }
            ) { index ->
                val folder = folders[index]
                val isSelected = folder.id in selectedFolders

                FolderCard(
                    folder = folder,
                    isSelected = isSelected,
                    selectionEnabled = isSelectionMode,
                    onClick = {
                        scope.launch(Dispatchers.Main) {
                            VM.refreshScreen(folder.id)
                            lazyListState.animateScrollToItem(0)
                        }
                    },
                    onLongPress = {
                        VM.enterSelectionMode()
                        VM.toggleMultiSelectFolder(folder.id)
                    }
                )
            }

            // Bookmarks with multiselect support
            items(
                count = bookmarks.size,
                key = { bookmarks[it].id },
                contentType = { "bookmark" }
            ) { index ->
                val bookmark = bookmarks[index]
                val isSelected = bookmark.id in selectedBookmarks

                SwipeBox(
                    modifier = Modifier,
                    onDelete = {
                        scope.launch(Dispatchers.IO) {
                            VM.deleteBookmark(bookmark)
                        }
                    },
                    onEdit = {}
                ) {
                    BookmarkCard(
                        bookmark = bookmark,
                        isSelected = isSelected,
                        selectionEnabled = isSelectionMode,
                        onClick = {
                            if (isSelectionMode) {
                                VM.toggleMultiSelectBookmark(bookmark.id)
                            } else {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    data = Uri.parse(bookmark.rawUrl)
                                }
                                context.startActivity(intent)
                            }
                        },
                        onLongPress = {
                            VM.enterSelectionMode()
                            VM.toggleMultiSelectBookmark(bookmark.id)
                        }
                    )
                    Divider(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        color = Color.Black,
                    )
                }
            }
        }
    }
}

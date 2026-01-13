package xyz.graphitenerd.tassel.screens.folders

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Divider
import androidx.compose.material.ModalBottomSheetValue
import androidx.compose.material.Scaffold
import androidx.compose.material.Snackbar
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarResult
import androidx.compose.material.Text
import androidx.compose.material.rememberModalBottomSheetState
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
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.FolderPlus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.R
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.FileTree
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.FolderCard
import xyz.graphitenerd.tassel.ui.HomeAppBar
import xyz.graphitenerd.tassel.ui.SelectionTopBar
import xyz.graphitenerd.tassel.ui.SwipeBox

@SuppressLint("UnusedMaterialScaffoldPaddingParameter")
@Composable
fun FolderScreen(
    VM: FolderViewModel,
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

    val showCreateFolderSheet by VM.showCreateFolderSheet.collectAsStateWithLifecycle()
    val snackbarMessage by VM.snackbarMessage.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val scaffoldState = rememberScaffoldState()
    val context = LocalContext.current
    val bottomSheetState = rememberModalBottomSheetState(
        initialValue = ModalBottomSheetValue.Hidden,
        skipHalfExpanded = true
    )
    val createFolderSheetState = rememberModalBottomSheetState(
        initialValue = ModalBottomSheetValue.Hidden,
        skipHalfExpanded = true
    )

    // Collect folder selection state
    val folderSelectionState by VM.folderSelectionStateFlow.collectAsStateWithLifecycle(
        lifecycle = LocalLifecycleOwner.current.lifecycle
    )

    val snackbarState by VM.deletedBookmark.collectAsStateWithLifecycle(lifecycle = LocalLifecycleOwner.current.lifecycle)

    // BackHandler for folder navigation (only when not in selection mode)
    BackHandler(currentFolder?.parentId != null && currentFolder?.id != 1L && !isSelectionMode) {
        currentFolder?.parentId?.let { VM.refreshScreen(it) }
    }

    // BackHandler for selection mode
    BackHandler(enabled = isSelectionMode) {
        VM.clearAllSelections()
    }

    // Sync bottom sheet state with folder selection state
    LaunchedEffect(folderSelectionState.showFolderSelector) {
        if (folderSelectionState.showFolderSelector) {
            bottomSheetState.show()
        } else {
            bottomSheetState.hide()
        }
    }

    // Handle back press to close bottom sheet
    BackHandler(enabled = bottomSheetState.isVisible) {
        scope.launch {
            bottomSheetState.hide()
            folderSelectionState.toggleFolderSelection()
        }
    }

    // Sync create folder sheet state
    LaunchedEffect(showCreateFolderSheet) {
        if (showCreateFolderSheet) {
            createFolderSheetState.show()
        } else {
            createFolderSheetState.hide()
        }
    }

    // Handle back press to close create folder sheet
    BackHandler(enabled = createFolderSheetState.isVisible) {
        VM.hideCreateFolderSheet()
    }

    // Handle snackbar for folder creation
    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            scaffoldState.snackbarHostState.showSnackbar(snackbarMessage!!)
            VM.clearSnackbarMessage()
        }
    }

    FolderBottomSheet(
        sheetState = createFolderSheetState,
        currentFolder = folderSelectionState.currentFolder,
        selectedFolder = null,
        onNavigateToFolder = { folderSelectionState.onClick(it) },
        onFolderSelected = { },
        onCreateFolder = { name -> VM.createFolder(name) },
        onDismiss = { VM.hideCreateFolderSheet() },
        onConfirm = { },
        isCreateMode = true,
        createButtonEnabled = true
    ) {
        FolderBottomSheet(
        sheetState = bottomSheetState,
        currentFolder = folderSelectionState.currentFolder,
        selectedFolder = folderSelectionState.selectedFolder,
        onNavigateToFolder = { folderSelectionState.onClick(it) },
        onFolderSelected = { folder ->
            if (folder.folderId == folderSelectionState.selectedFolder?.folderId) {
                folderSelectionState.onFolderSelected(FileTree())
            } else {
                folderSelectionState.onFolderSelected(folder)
            }
        },
        onCreateFolder = { name ->
            folderSelectionState.createFolder(name)
        },
        onDismiss = {
            scope.launch {
                bottomSheetState.hide()
                folderSelectionState.toggleFolderSelection()
                folderSelectionState.onFolderSelected(FileTree())
            }
        },
        onConfirm = {
            VM.moveSelectedItems()
            scope.launch {
                bottomSheetState.hide()
            }
        }
    ) {
        Scaffold(
            scaffoldState = scaffoldState,
            topBar = {
                if (isSelectionMode) {
                    SelectionTopBar(
                        selectedCount = selectedFolders.size + selectedBookmarks.size,
                        onCloseSelection = { VM.clearAllSelections() },
                        onDelete = { VM.deleteSelectedItems() },
                        onMoveToFolder = { folderSelectionState.toggleFolderSelection() },
                        onSelectAll = { VM.selectAllInCurrentFolder() }
                    )
                } else {
                    Column() {
                        HomeAppBar(
                            actionIcon = rememberVectorPainter(image = FontAwesomeIcons.Solid.FolderPlus),
                            onClickActionButton = {
                                VM.showCreateFolderSheet()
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
    }
}

package xyz.graphitenerd.tassel.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.paging.compose.collectAsLazyPagingItems
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionScreen
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionViewModel
import xyz.graphitenerd.tassel.screens.create.AddBookmarkScreen
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.screens.folders.FolderScreen
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
import xyz.graphitenerd.tassel.screens.login.LoginScreen
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.screens.settings.SettingsScreen

/**
 * Shows the top of [backStack]. Each entry has its own ViewModels and saved state, so two folders
 * on the stack keep their own selection, and popping an entry clears what it held.
 *
 * On a [wide] window (600 dp or more) the two newest folder levels show side by side, with
 * [paneFooter] at the foot of the folder list; any other screen keeps one full pane. The panes are
 * only a way of drawing the same stack, so a fold or a resize keeps every entry and its state.
 */
@Composable
fun TasselNavDisplay(
    backStack: NavBackStack<NavKey>,
    modifier: Modifier = Modifier,
    onOpenDrawer: () -> Unit = {},
    wide: Boolean = false,
    paneFooter: @Composable () -> Unit = {}
) {
    // Settings and sign-in share one account state for the whole activity.
    val account: AccountViewModel = hiltViewModel()
    val goBack: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    val panes = remember(paneFooter) { FolderPaneSceneStrategy(paneFooter) }

    NavDisplay(
        backStack = backStack,
        modifier = modifier.fillMaxSize(),
        onBack = goBack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        // No strategy, or none that takes the top entry, falls back to one full pane.
        sceneStrategies = if (wide) listOf(panes) else emptyList(),
        entryProvider = entryProvider {
            entry<TasselRoute.Recents> {
                val vm: BookmarkViewModel = hiltViewModel()
                val sheetState = vm.folderSheet.state.collectAsStateWithLifecycle()
                val collections = vm.smartCollectionsWithCounts.collectAsStateWithLifecycle()
                RecentScreen(
                    bookmarks = vm.bookmarksPagingData.collectAsLazyPagingItems(),
                    recentScreenState = vm.recentScreenState.value,
                    folderSheetState = sheetState.value,
                    folderSheetEvents = vm.folderSheet.events,
                    onMoveSelected = vm::openMoveSheet,
                    onConfirmMove = vm::confirmMove,
                    searchScreenState = vm.searchScreenState.value,
                    onEvent = vm::onEvent,
                    onDeleteBookmarks = vm::deleteBookmark,
                    onUndoDelete = vm::addBookmarks,
                    onDeleteSnackbarDone = vm::deleteSnackbarDone,
                    smartCollections = collections.value,
                    onCollectionClick = { backStack.add(TasselRoute.SmartCollection(it.id)) },
                    onBookmarkOpen = vm::trackBookmarkOpen,
                    onOpenDrawer = onOpenDrawer,
                    onNavigateToAddNew = { backStack.add(TasselRoute.AddBookmark()) },
                    onUndoMove = vm::undoMove,
                    onMoveSnackbarDone = vm::moveSnackbarDone,
                    onEditBookmark = { backStack.add(TasselRoute.EditBookmark(it)) }
                )
            }
            entry<TasselRoute.Folders>(
                metadata = { mapOf(FOLDER_ID_METADATA to it.folderId) }
            ) { key ->
                val vm = hiltViewModel<FolderViewModel, FolderViewModel.Factory> {
                    it.create(key.folderId)
                }
                // A folder deleted while on screen hands its entry to its parent, so the stack, the
                // pane metadata and Up all name the folder the screen shows.
                val goneTo by vm.goneTo.collectAsState()
                LaunchedEffect(goneTo) {
                    goneTo?.let { backStack.replaceGoneFolder(key, it) }
                }
                FolderScreen(
                    VM = vm,
                    onOpenFolder = { backStack.add(TasselRoute.Folders(it)) },
                    onAddBookmark = { backStack.add(TasselRoute.AddBookmark(it)) },
                    onNavigateToFolder = { path, target -> backStack.popToFolder(path, target) },
                    onOpenDrawer = onOpenDrawer,
                    onEditBookmark = { backStack.add(TasselRoute.EditBookmark(it)) },
                    onShowFolder = { backStack.showFolderBeside(it) }
                )
            }
            entry<TasselRoute.SmartCollection> { key ->
                val vm = hiltViewModel<SmartCollectionViewModel, SmartCollectionViewModel.Factory> {
                    it.create(key.collectionId)
                }
                val count = vm.count.collectAsStateWithLifecycle()
                val sheetState = vm.folderSheet.state.collectAsStateWithLifecycle()
                vm.collection?.let { collection ->
                    SmartCollectionScreen(
                        collection = collection,
                        bookmarks = vm.bookmarks.collectAsLazyPagingItems(),
                        state = vm.uiState.value,
                        onEvent = vm::onEvent,
                        onBackClick = goBack,
                        count = count.value,
                        deleteAction = vm::deleteBookmark,
                        onDeleteSelected = vm::deleteSelected,
                        onUndoDelete = vm::undoDelete,
                        onDeleteSnackbarDone = vm::deleteSnackbarDone,
                        folderSheetState = sheetState.value,
                        folderSheetEvents = vm.folderSheet.events,
                        onMoveSelected = vm::openMoveSheet,
                        onConfirmMove = vm::confirmMove,
                        onBookmarkOpen = vm::trackBookmarkOpen,
                        onAddBookmark = { backStack.add(TasselRoute.AddBookmark()) },
                        onEditBookmark = { backStack.add(TasselRoute.EditBookmark(it)) }
                    )
                }
            }
            entry<TasselRoute.AddBookmark> { key ->
                AddBookmarkScreen(
                    addNewVM = hiltViewModel<NewBookmarkViewModel, NewBookmarkViewModel.Factory> {
                        it.create(key)
                    },
                    onBack = goBack
                )
            }
            entry<TasselRoute.EditBookmark> { key ->
                AddBookmarkScreen(
                    addNewVM = hiltViewModel<NewBookmarkViewModel, NewBookmarkViewModel.Factory> {
                        it.create(key)
                    },
                    onBack = goBack
                )
            }
            entry<TasselRoute.Settings> {
                SettingsScreen(
                    account = account,
                    onSignInClick = { backStack.add(TasselRoute.Login) },
                    onBackClick = goBack
                )
            }
            entry<TasselRoute.Login> {
                LoginScreen(
                    account = account,
                    // Signed in, the stack returns to its root, Recents.
                    onSignedIn = { while (backStack.size > 1) backStack.removeLastOrNull() }
                )
            }
        }
    )
}

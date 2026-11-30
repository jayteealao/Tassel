package xyz.graphitenerd.tassel.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.paging.compose.collectAsLazyPagingItems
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

@Composable
fun TasselNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    bookmarkViewModel: BookmarkViewModel = hiltViewModel(),
    folderViewModel: FolderViewModel =
        androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<FolderViewModel, FolderViewModel.Factory> {
            it.create(1L)
        },
    authViewModel: AuthViewModel = hiltViewModel(),
    onOpenDrawer: () -> Unit = {}
) {
    val recentScreenState = bookmarkViewModel.recentScreenState
    val folderSheetState = folderViewModel.folderSheet.state.collectAsStateWithLifecycle(
        LocalLifecycleOwner.current
    )

    val bookmarks = bookmarkViewModel.bookmarksPagingData.collectAsLazyPagingItems()
    val searchScreenState = bookmarkViewModel.searchScreenState
    val recentsSheetState = bookmarkViewModel.folderSheet.state.collectAsStateWithLifecycle(
        LocalLifecycleOwner.current
    )
    val smartCollections = bookmarkViewModel.smartCollectionsWithCounts.collectAsStateWithLifecycle(
        LocalLifecycleOwner.current
    )

    NavHost(
        modifier = modifier.fillMaxSize(),
        navController = navController,
        startDestination = Screens.RECENTS.name
    ) {
        composable(Screens.RECENTS.name) {
            RecentScreen(
                bookmarks = bookmarks,
                recentScreenState = recentScreenState.value,
                folderSheetState = recentsSheetState.value,
                folderSheetEvents = bookmarkViewModel.folderSheet.events,
                onMoveSelected = bookmarkViewModel::openMoveSheet,
                onConfirmMove = bookmarkViewModel::confirmMove,
                searchScreenState = searchScreenState.value,
                onEvent = bookmarkViewModel::onEvent,
                onDeleteBookmarks = bookmarkViewModel::deleteBookmark,
                onUndoDelete = bookmarkViewModel::addBookmarks,
                smartCollections = smartCollections.value,
                onCollectionClick = { collection ->
                    navController.navigate("${Screens.COLLECTION.name}/${collection.id}")
                },
                onBookmarkOpen = { bookmark ->
                    bookmarkViewModel.trackBookmarkOpen(bookmark)
                },
                onOpenDrawer = onOpenDrawer,
                onNavigateToAddNew = {
                    navController.navigate("${Screens.ADDNEW.name}?folderId=1")
                }
            )
        }

        composable(
            "${Screens.ADDNEW.name}?id={id}&folderId={folderId}",
            arguments = listOf(
                navArgument("id") {
                    type = NavType.StringType
                    defaultValue = "0"
                },
                navArgument("folderId") {
                    type = NavType.StringType
                    defaultValue = "1"
                }
            )
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getString("id")?.toLongOrNull() ?: 0L
            val folderId = backStackEntry.arguments?.getString("folderId")?.toLongOrNull() ?: 1L
            val route = if (id != 0L) {
                xyz.graphitenerd.tassel.navigation.TasselRoute.EditBookmark(id)
            } else {
                xyz.graphitenerd.tassel.navigation.TasselRoute.AddBookmark(folderId)
            }
            AddBookmarkScreen(
                addNewVM = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<
                    NewBookmarkViewModel,
                    NewBookmarkViewModel.Factory
                    >(key = route.toString()) { it.create(route) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screens.FOLDERS.name) {
            FolderScreen(
                VM = folderViewModel,
                onOpenFolder = folderViewModel::refreshScreen,
                onAddBookmark = { folderId ->
                    navController.navigate("${Screens.ADDNEW.name}?folderId=$folderId")
                }
//                navController = navController
            )
        }
        composable(Screens.SETTINGS.name) {
            SettingsScreen(
                authViewModel = authViewModel,
                onSignInClick = {
                    navController.navigate(Screens.LOGIN.name)
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screens.LOGIN.name) {
            LoginScreen(
                authViewModel = authViewModel,
                onBackClick = { navController.popBackStack() },
                onSignInSuccess = { navController.popBackStack() }
            )
        }

        composable(
            "${Screens.COLLECTION.name}/{collectionId}",
            arguments = listOf(
                navArgument("collectionId") {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val collectionId = backStackEntry.arguments?.getString("collectionId") ?: ""
            val collectionViewModel =
                androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<
                    SmartCollectionViewModel,
                    SmartCollectionViewModel.Factory
                    >(key = collectionId) { it.create(collectionId) }

            collectionViewModel.collection?.let {
                SmartCollectionScreen(
                    collection = it,
                    bookmarks = collectionViewModel.bookmarks.collectAsLazyPagingItems(),
                    state = collectionViewModel.uiState.value,
                    onEvent = collectionViewModel::onEvent,
                    onBackClick = { navController.popBackStack() },
                    deleteAction = collectionViewModel::deleteBookmark,
                    onBookmarkOpen = collectionViewModel::trackBookmarkOpen
                )
            }
        }
    }
}

enum class Screens {
    RECENTS,
    FOLDERS,
    ADDNEW,
    SETTINGS,
    LOGIN,
    COLLECTION
}

package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionScreen
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionViewModel
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * A selection belongs to the screen it was made on: leaving a collection leaves its selection
 * behind, and a selection on Recents never shows in a collection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class SelectionScopeTest {

    @get:Rule
    val compose = createComposeRule()

    /** The ViewModels run their work at once, whatever an earlier test left as the main thread. */
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    private val repo = FakeRepository(rustBookmarks, rustFolders)
    private val dispatcher = UnconfinedTestDispatcher()
    private val readLater = TasselRoute.SmartCollection(SmartCollection.ReadLater.id)

    /** A row on the first screen of Recents, and in Read later too. */
    private val recentsRow = "Getting Started – Read Rust"

    private fun show(backStack: NavBackStack<NavKey>) {
        compose.setContent {
            TasselTheme(darkTheme = false) {
                NavDisplay(
                    backStack = backStack,
                    onBack = { backStack.removeLastOrNull() },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator()
                    ),
                    entryProvider = entryProvider {
                        entry<TasselRoute.Recents> {
                            val vm = viewModel {
                                BookmarkViewModel(
                                    repo,
                                    repo,
                                    mock(StorageServiceImpl::class.java),
                                    mock(AccountServiceImpl::class.java),
                                    SavedStateHandle(),
                                    dispatcher
                                )
                            }
                            RecentScreen(
                                bookmarks = vm.bookmarksPagingData.collectAsLazyPagingItems(),
                                recentScreenState = vm.recentScreenState.value,
                                searchScreenState = vm.searchScreenState.value,
                                onEvent = vm::onEvent
                            )
                        }
                        entry<TasselRoute.SmartCollection> { key ->
                            val vm = viewModel {
                                SmartCollectionViewModel(
                                    repo,
                                    repo,
                                    dispatcher,
                                    SavedStateHandle(),
                                    key.collectionId
                                )
                            }
                            val count by vm.count.collectAsState()
                            SmartCollectionScreen(
                                collection = SmartCollection.ReadLater,
                                bookmarks = vm.bookmarks.collectAsLazyPagingItems(),
                                state = vm.uiState.value,
                                onEvent = vm::onEvent,
                                onBackClick = { backStack.removeLastOrNull() },
                                count = count
                            )
                        }
                    }
                )
            }
        }
    }

    @Test
    fun aCollectionSelectionStaysInItsEntry() {
        val backStack = NavBackStack<NavKey>(TasselRoute.Recents)
        show(backStack)
        awaitText("Recents")

        compose.runOnIdle { backStack.add(readLater) }
        awaitText("Read later")
        awaitText("Serious Eats")
        compose.onNodeWithText("Serious Eats").performTouchInput { longClick() }
        awaitText("1 selected")

        // Pop the collection without ending its selection.
        compose.runOnIdle { backStack.removeLastOrNull() }
        awaitGone("1 selected")
        awaitText("Recents")
        compose.onAllNodesWithText("selected", substring = true).assertCountEquals(0)
        compose.onAllNodes(isSelected()).assertCountEquals(0)

        // Opening the collection again makes a new entry, with no selection.
        compose.runOnIdle { backStack.add(readLater) }
        awaitText("Read later")
        awaitText("Serious Eats")
        compose.onAllNodesWithText("selected", substring = true).assertCountEquals(0)
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }

    @Test
    fun aRecentsSelectionDoesNotShowInACollection() {
        val backStack = NavBackStack<NavKey>(TasselRoute.Recents)
        show(backStack)
        awaitText(recentsRow)
        compose.onNodeWithText(recentsRow).performTouchInput { longClick() }
        awaitText("1 selected")

        compose.runOnIdle { backStack.add(readLater) }
        awaitText("Read later")
        awaitText("Serious Eats")

        compose.onAllNodesWithText("selected", substring = true).assertCountEquals(0)
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }

    private fun awaitText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitGone(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }
}

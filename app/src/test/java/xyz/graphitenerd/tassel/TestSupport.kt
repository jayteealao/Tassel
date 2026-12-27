package xyz.graphitenerd.tassel

import androidx.lifecycle.SavedStateHandle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import kotlinx.coroutines.test.TestDispatcher
import org.mockito.Mockito.mock
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl

/** The load states of a list whose first page is [refresh] and that has no more pages. */
fun loadStates(refresh: LoadState) = LoadStates(
    refresh = refresh,
    prepend = LoadState.NotLoading(endOfPaginationReached = true),
    append = LoadState.NotLoading(endOfPaginationReached = true)
)

/** The load states of a list that has loaded every row. */
val allLoaded = loadStates(LoadState.NotLoading(endOfPaginationReached = true))

/** The ViewModel of Recents over [repository], signed out, with no cloud behind it. */
fun bookmarkViewModel(
    repository: FakeRepository,
    dispatcher: TestDispatcher,
    savedState: SavedStateHandle = SavedStateHandle()
) = BookmarkViewModel(
    repository,
    repository,
    mock(StorageServiceImpl::class.java),
    mock(AccountServiceImpl::class.java),
    savedState,
    dispatcher
)

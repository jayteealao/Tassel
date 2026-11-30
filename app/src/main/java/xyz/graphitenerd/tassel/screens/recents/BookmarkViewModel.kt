package xyz.graphitenerd.tassel.screens.recents

import android.util.Log
import androidx.appstate.transform.transform
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.BookmarkId
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.StorageService
import xyz.graphitenerd.tassel.ui.foldersheet.FolderMoveController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.state.LongListSaver
import xyz.graphitenerd.tassel.ui.state.transformContainer

/** Recents: the newest bookmarks, search, selection and moving bookmarks to a folder. */
@HiltViewModel
class BookmarkViewModel @Inject constructor(
    private val bookmarkRepository: BookmarkRepository,
    private val folderRepository: FolderRepository,
    private val storageService: StorageService,
    private val accountService: AccountService,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    val bookmarksPagingData: StateFlow<PagingData<Bookmark>> =
        bookmarkRepository.bookmarksPagingData()
            .cachedIn(viewModelScope)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PagingData.empty())

    private val deletedBookmarks = MutableStateFlow<List<Bookmark>>(emptyList())

    /** EMPTY until the list first loads, then RECENT. */
    private val listState = MutableStateFlow(ScreenState.EMPTY)
    private val searchResults = MutableStateFlow<List<Bookmark>>(emptyList())

    private val events = Channel<RecentsEvent>(Channel.UNLIMITED)

    /** The folder sheet of Recents, for moving selected bookmarks. */
    val folderSheet = FolderSheetController(folderRepository, viewModelScope, dispatcher)
    private val mover = FolderMoveController(bookmarkRepository, folderRepository, folderSheet, viewModelScope, dispatcher)

    /**
     * Selection, selection mode, the search query and whether results show are saved with the
     * screen, so they come back after rotation and after the system closes the app.
     */
    private val uiState: State<RecentsUiState> = transform(
        initialValue = RecentsUiState(),
        scope = viewModelScope,
        container = savedStateHandle.transformContainer("recents"),
        dispatcher = dispatcher
    ) {
        var selected by rememberSaveable(stateSaver = LongListSaver) { mutableStateOf(emptyList()) }
        var selectionMode by rememberSaveable { mutableStateOf(false) }
        var query by rememberSaveable { mutableStateOf("") }
        var searchOpen by rememberSaveable { mutableStateOf(false) }
        val deleted by deletedBookmarks.collectAsState()
        val list by listState.collectAsState()
        val results by searchResults.collectAsState()

        LaunchedEffect(Unit) {
            if (searchOpen && query.isNotEmpty()) search(query)
            for (event in events) {
                when (event) {
                    is RecentsEvent.SelectBookmark -> {
                        selected = if (event.isSelected) selected - event.id else selected + event.id
                        if (selected.isEmpty()) selectionMode = false
                    }
                    RecentsEvent.ToggleSelectionMode -> selectionMode = !selectionMode
                    RecentsEvent.ClearSelection -> {
                        selected = emptyList()
                        selectionMode = false
                    }
                    is RecentsEvent.SelectIds -> {
                        selected = event.ids
                        selectionMode = true
                    }
                    is RecentsEvent.QueryChanged -> query = event.query
                    is RecentsEvent.ShowSearchResults -> searchOpen = event.show
                    RecentsEvent.Search -> search(query)
                    RecentsEvent.SelectAll -> Unit // resolved to SelectIds in onEvent
                }
            }
        }

        RecentsUiState(
            recent = RecentScreenState(
                selectedBookmarks = selected,
                isSelectionMode = selectionMode,
                deletedBookmarks = deleted,
                screenState = if (searchOpen) ScreenState.SEARCH else list
            ),
            search = SearchScreenState(
                searchQuery = query,
                showSearchResults = searchOpen,
                searchResults = results
            )
        )
    }

    val recentScreenState: State<RecentScreenState> = derivedStateOf { uiState.value.recent }
    val searchScreenState: State<SearchScreenState> = derivedStateOf { uiState.value.search }

    init {
        initializeUserStorage()
        viewModelScope.launch {
            bookmarksPagingData.collect {
                if (it != PagingData.empty<Bookmark>()) listState.value = ScreenState.RECENT
            }
        }
    }

    fun onEvent(event: RecentsEvent) {
        when (event) {
            RecentsEvent.SelectAll -> viewModelScope.launch(dispatcher) {
                events.send(RecentsEvent.SelectIds(bookmarkRepository.getAllBookmarkIds()))
            }
            else -> events.trySend(event)
        }
    }

    private fun search(query: String) {
        viewModelScope.launch(dispatcher) {
            searchResults.value = bookmarkRepository.searchBookmarks(query)
        }
    }

    /** Opens the folder sheet to move [ids] out of Recents. */
    fun openMoveSheet(ids: List<Long>) = mover.open(ids, "Recents")

    /** Moves [ids] into the folder the sheet confirms, then ends the selection. */
    fun confirmMove(ids: List<Long>) = mover.confirm(ids, emptyList()) {
        onEvent(RecentsEvent.ClearSelection)
    }

    fun addBookmarks(bookmarks: List<Bookmark>) {
        viewModelScope.launch(dispatcher) {
            bookmarkRepository.addBookmarks(bookmarks)
        }
    }

    fun log(message: String) = Log.d(this.javaClass.name, message)

    fun deleteBookmark(bookmarkIds: List<Long>) {
        viewModelScope.launch(dispatcher) {
            deletedBookmarks.value += bookmarkRepository.getBookmarksById(bookmarkIds)
            bookmarkRepository.deleteBookmark(bookmarkIds.map { BookmarkId(it) }.toTypedArray())
        }
    }

    fun syncBookmarksToCloud() {
        viewModelScope.launch(dispatcher) { bookmarkRepository.syncUnsyncedBookmarks() }
    }

    private fun initializeUserStorage() {
        if (accountService.hasUser() and !storageService.isUserSet()) {
            storageService.setUserId(accountService.getUserId())
        }
    }

    // Smart Collections

    val smartCollectionsWithCounts: StateFlow<List<SmartCollectionWithCount>> =
        bookmarkRepository.getSmartCollectionsWithCounts()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    fun getSmartCollectionBookmarks(collection: SmartCollection): StateFlow<PagingData<Bookmark>> =
        bookmarkRepository.getSmartCollectionBookmarks(collection)
            .cachedIn(viewModelScope)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PagingData.empty())

    fun toggleReadStatus(bookmark: Bookmark) {
        bookmarkRepository.updateReadStatus(bookmark.rawUrl, !bookmark.isRead)
    }

    fun toggleFavoriteStatus(bookmark: Bookmark) {
        bookmarkRepository.updateFavoriteStatus(bookmark.rawUrl, !bookmark.isFavorite)
    }

    fun trackBookmarkOpen(bookmark: Bookmark) {
        bookmarkRepository.incrementOpenCount(bookmark.rawUrl)
    }
}

/** What a person does on Recents. */
sealed interface RecentsEvent {
    /** Taps bookmark [id] in selection mode; [isSelected] is whether it was selected before. */
    data class SelectBookmark(val id: Long, val isSelected: Boolean) : RecentsEvent
    data object ToggleSelectionMode : RecentsEvent
    data object ClearSelection : RecentsEvent
    data object SelectAll : RecentsEvent
    data class SelectIds(val ids: List<Long>) : RecentsEvent
    data class QueryChanged(val query: String) : RecentsEvent
    data class ShowSearchResults(val show: Boolean) : RecentsEvent
    data object Search : RecentsEvent
}

data class RecentsUiState(
    val recent: RecentScreenState = RecentScreenState(),
    val search: SearchScreenState = SearchScreenState()
)

data class RecentScreenState(
    val selectedBookmarks: List<Long> = emptyList(),
    val isSelectionMode: Boolean = false,
    val deletedBookmarks: List<Bookmark> = emptyList(),
    val screenState: ScreenState = ScreenState.EMPTY
)

data class SearchScreenState(
    val searchQuery: String = "",
    val showSearchResults: Boolean = false,
    val searchResults: List<Bookmark> = emptyList()
)

enum class ScreenState {
    SEARCH,
    RECENT,
    EMPTY
}

package xyz.graphitenerd.tassel.screens.recents

import android.util.Log
import androidx.appstate.transform.transform
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.BookmarkId
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.StorageService
import xyz.graphitenerd.tassel.ui.foldersheet.FolderMoveController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord
import xyz.graphitenerd.tassel.ui.foldersheet.UndoFallback
import xyz.graphitenerd.tassel.ui.search.folderPathLabels
import xyz.graphitenerd.tassel.ui.state.LongSetSaver
import xyz.graphitenerd.tassel.ui.state.transformContainer

/** Recents: the newest bookmarks, search, selection and moving bookmarks to a folder. */
@HiltViewModel
class BookmarkViewModel @Inject constructor(
    private val bookmarkRepository: IBookmarkRepository,
    private val folderRepository: IFolderRepository,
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

    /** The search the screen asks for now: none while search is closed. */
    private val searchRequest = MutableStateFlow<SearchRequest?>(null)

    /**
     * The results of the search asked for last. A new query waits [SEARCH_DEBOUNCE_MS] for the
     * person to stop typing, and a query still running is dropped for the newer one. The results
     * follow the database, so a delete or a move shows without a new search.
     */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchOutcome: StateFlow<SearchOutcome> = searchRequest
        .debounce { if (it == null) 0L else SEARCH_DEBOUNCE_MS }
        .distinctUntilChanged()
        .flatMapLatest { request ->
            if (request == null) {
                flowOf(SearchOutcome.Idle)
            } else {
                combine(
                    bookmarkRepository.observeSearch(request.query).distinctUntilChanged(),
                    flow { emit(folderPathLabels(folderRepository.getFolders())) }
                ) { found, paths ->
                    val results = found.map {
                        SearchResult(
                            bookmark = it,
                            folderLabel = paths[it.folderId ?: HOME_FOLDER_ID]
                                ?: FolderSheetCopy.HOME
                        )
                    }
                    SearchOutcome.Loaded(request.query, results) as SearchOutcome
                }.catch { emit(SearchOutcome.Failed(request.query)) }
            }
        }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchOutcome.Idle)

    private val events = Channel<RecentsEvent>(Channel.UNLIMITED)

    /** The folder sheet of Recents, for moving selected bookmarks. */
    private val mover = FolderMoveController(bookmarkRepository, folderRepository, viewModelScope, dispatcher)
    val folderSheet = mover.sheet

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
        var selected by rememberSaveable(stateSaver = LongSetSaver) { mutableStateOf(emptySet()) }
        var selectionMode by rememberSaveable { mutableStateOf(false) }
        var query by rememberSaveable { mutableStateOf("") }
        var searchOpen by rememberSaveable { mutableStateOf(false) }
        var attempt by rememberSaveable { mutableIntStateOf(0) }
        val deleted by deletedBookmarks.collectAsState()
        val outcome by searchOutcome.collectAsState()
        val lastMove by mover.lastMove.collectAsState()
        val undoFallback by mover.undoFallback.collectAsState()

        // A restored query searches again by itself, as does every change of the query.
        LaunchedEffect(query, searchOpen, attempt) {
            searchRequest.value = if (searchOpen) SearchRequest(query, attempt) else null
        }

        LaunchedEffect(Unit) {
            for (event in events) {
                when (event) {
                    is RecentsEvent.SelectBookmark -> {
                        selected =
                            if (event.isSelected) selected - event.id else selected + event.id
                        if (selected.isEmpty()) selectionMode = false
                    }

                    RecentsEvent.ToggleSelectionMode -> selectionMode = !selectionMode

                    RecentsEvent.ClearSelection -> {
                        selected = emptySet()
                        selectionMode = false
                    }

                    is RecentsEvent.SelectIds -> {
                        selected = event.ids.toSet()
                        selectionMode = true
                    }

                    is RecentsEvent.QueryChanged -> {
                        query = event.query
                        if (event.query.isNotBlank()) searchOpen = true
                    }

                    // Closing search keeps the query, so opening it again shows the same results.
                    is RecentsEvent.ShowSearchResults -> searchOpen = event.show

                    RecentsEvent.ClearQuery -> query = ""

                    RecentsEvent.RetrySearch -> attempt++

                    RecentsEvent.SelectAll -> Unit // resolved to SelectIds in onEvent
                }
            }
        }

        RecentsUiState(
            recent = RecentScreenState(
                selectedBookmarks = selected,
                isSelectionMode = selectionMode,
                deletedBookmarks = deleted,
                screenState = if (searchOpen) ScreenState.SEARCH else ScreenState.RECENT,
                lastMove = lastMove,
                undoFallback = undoFallback
            ),
            search = searchScreenState(query, searchOpen, outcome)
        )
    }

    val recentScreenState: State<RecentScreenState> = derivedStateOf { uiState.value.recent }
    val searchScreenState: State<SearchScreenState> = derivedStateOf { uiState.value.search }

    init {
        initializeUserStorage()
    }

    fun onEvent(event: RecentsEvent) {
        when (event) {
            RecentsEvent.SelectAll -> viewModelScope.launch(dispatcher) {
                events.send(RecentsEvent.SelectIds(bookmarkRepository.getAllBookmarkIds()))
            }

            else -> events.trySend(event)
        }
    }

    /** Opens the folder sheet to move [ids] out of Recents. */
    fun openMoveSheet(ids: List<Long>) = mover.open(ids, "Recents")

    /** Moves [ids] into the folder the sheet confirms, then ends the selection. */
    fun confirmMove(ids: List<Long>) = mover.confirm(ids, emptyList()) {
        onEvent(RecentsEvent.ClearSelection)
    }

    /** Puts each bookmark of [record] back in the folder it came from. */
    fun undoMove(record: MoveRecord) = mover.undo(record)

    /** The move snackbar closed without an undo. */
    fun moveSnackbarDone() = mover.clearLastMove()

    fun addBookmarks(bookmarks: List<Bookmark>) {
        viewModelScope.launch(dispatcher) {
            bookmarkRepository.addBookmarks(bookmarks)
        }
    }

    fun log(message: String) = Log.d(this.javaClass.name, message)

    /**
     * Deletes [bookmarkIds] and keeps them for one Undo. A newer delete takes the Undo over, so
     * Undo never brings back a deletion the person already let stand.
     */
    fun deleteBookmark(bookmarkIds: List<Long>) {
        viewModelScope.launch(dispatcher) {
            deletedBookmarks.value = bookmarkRepository.getBookmarksById(bookmarkIds)
            bookmarkRepository.deleteBookmark(bookmarkIds.map { BookmarkId(it) }.toTypedArray())
        }
    }

    /** The delete snackbar of [shown] closed, by Undo or by time: it does not come back. */
    fun deleteSnackbarDone(shown: List<Bookmark>) {
        deletedBookmarks.compareAndSet(shown, emptyList())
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

    /** Taps the clear button of the search pill: the query empties and every bookmark shows. */
    data object ClearQuery : RecentsEvent

    /** Asks again after a search failed. */
    data object RetrySearch : RecentsEvent
}

data class RecentsUiState(
    val recent: RecentScreenState = RecentScreenState(),
    val search: SearchScreenState = SearchScreenState()
)

data class RecentScreenState(
    val selectedBookmarks: Set<Long> = emptySet(),
    val isSelectionMode: Boolean = false,
    val deletedBookmarks: List<Bookmark> = emptyList(),
    val screenState: ScreenState = ScreenState.RECENT,
    /** The last move, shown in a snackbar with Undo until it closes. */
    val lastMove: MoveRecord? = null,
    /** The last undo that sent bookmarks to Home because their folder is gone. */
    val undoFallback: UndoFallback? = null
)

/**
 * The search screen: the typed [searchQuery], the [results] of the last search that finished
 * (for [resultsQuery], which may be behind the typed query while a new search waits or runs)
 * and its [status].
 */
data class SearchScreenState(
    val searchQuery: String = "",
    val showSearchResults: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    val resultsQuery: String = "",
    val status: SearchStatus = SearchStatus.Loaded
)

/** One search result: the bookmark and the folder it is in, as "Rust / Articles". */
data class SearchResult(val bookmark: Bookmark, val folderLabel: String)

enum class SearchStatus {
    /** The query changed and its search has not finished: the debounce, or the query running. */
    Searching,
    Loaded,
    Failed
}

/** The query search runs; [attempt] grows with each retry, so a retry is never dropped as a repeat. */
data class SearchRequest(val query: String, val attempt: Int)

/** What the last search gave. */
sealed interface SearchOutcome {
    data object Idle : SearchOutcome
    data class Loaded(val query: String, val results: List<SearchResult>) : SearchOutcome
    data class Failed(val query: String) : SearchOutcome
}

/** How long search waits after the last keystroke before it runs. */
const val SEARCH_DEBOUNCE_MS = 250L

/** The screen state for [query] given the last [outcome]. */
internal fun searchScreenState(
    query: String,
    searchOpen: Boolean,
    outcome: SearchOutcome
): SearchScreenState {
    val base = SearchScreenState(searchQuery = query, showSearchResults = searchOpen)
    return when (outcome) {
        SearchOutcome.Idle -> base.copy(
            status = if (searchOpen) SearchStatus.Searching else SearchStatus.Loaded
        )

        is SearchOutcome.Loaded -> base.copy(
            results = outcome.results,
            resultsQuery = outcome.query,
            status = if (outcome.query == query) SearchStatus.Loaded else SearchStatus.Searching
        )

        is SearchOutcome.Failed -> base.copy(
            resultsQuery = outcome.query,
            status = if (outcome.query == query) SearchStatus.Failed else SearchStatus.Searching
        )
    }
}

/**
 * Whether Recents shows its list or the search results. Loading and an empty list are not states
 * here: the screen reads them from the paging load state.
 */
enum class ScreenState {
    SEARCH,
    RECENT
}

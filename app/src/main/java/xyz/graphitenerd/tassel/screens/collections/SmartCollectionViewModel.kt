package xyz.graphitenerd.tassel.screens.collections

import androidx.appstate.transform.transform
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.BookmarkId
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.ui.foldersheet.FolderMoveController
import xyz.graphitenerd.tassel.ui.state.LongSetSaver
import xyz.graphitenerd.tassel.ui.state.transformContainer

/**
 * One smart collection, with a selection of its own that Recents never sees: its count, moving
 * the selected bookmarks to a folder, and deleting them with an undo.
 */
@HiltViewModel(assistedFactory = SmartCollectionViewModel.Factory::class)
class SmartCollectionViewModel @AssistedInject constructor(
    private val bookmarkRepository: IBookmarkRepository,
    folderRepository: IFolderRepository,
    private val dispatcher: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle,
    @Assisted collectionId: String
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(collectionId: String): SmartCollectionViewModel
    }

    val collection: SmartCollection? = SmartCollection.getById(collectionId)

    val bookmarks: Flow<PagingData<Bookmark>> = collection
        ?.let { bookmarkRepository.getSmartCollectionBookmarks(it).cachedIn(viewModelScope) }
        ?: emptyFlow()

    /** How many bookmarks the collection holds; null until the first count arrives. */
    val count: StateFlow<Int?> = (
        collection?.let { bookmarkRepository.getSmartCollectionCount(it) } ?: flowOf(0)
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** The folder sheet of the collection, for moving selected bookmarks. */
    private val mover = FolderMoveController(bookmarkRepository, folderRepository, viewModelScope, dispatcher)
    val folderSheet = mover.sheet

    /** The bookmarks deleted last, for the snackbar that offers to bring them back. */
    private val deletedBookmarks = MutableStateFlow<List<Bookmark>>(emptyList())

    private val events = Channel<CollectionEvent>(Channel.UNLIMITED)

    val uiState: State<SmartCollectionUiState> = transform(
        initialValue = SmartCollectionUiState(),
        scope = viewModelScope,
        container = savedStateHandle.transformContainer("collection"),
        dispatcher = dispatcher
    ) {
        var selected by rememberSaveable(stateSaver = LongSetSaver) { mutableStateOf(emptySet()) }
        var selectionMode by rememberSaveable { mutableStateOf(false) }
        val deleted by deletedBookmarks.collectAsState()

        LaunchedEffect(Unit) {
            for (event in events) {
                when (event) {
                    is CollectionEvent.SelectBookmark -> {
                        selected =
                            if (event.isSelected) selected - event.id else selected + event.id
                        if (selected.isEmpty()) selectionMode = false
                    }

                    CollectionEvent.ToggleSelectionMode -> selectionMode = !selectionMode

                    CollectionEvent.ClearSelection -> {
                        selected = emptySet()
                        selectionMode = false
                    }

                    is CollectionEvent.EnterSelection -> {
                        if (event.id !in selected) selected = selected + event.id
                        selectionMode = true
                    }
                }
            }
        }

        SmartCollectionUiState(
            selectedBookmarks = selected,
            isSelectionMode = selectionMode,
            deletedBookmarks = deleted
        )
    }

    fun onEvent(event: CollectionEvent) {
        events.trySend(event)
    }

    /** Opens the folder sheet to move [ids] out of this collection. */
    fun openMoveSheet(ids: List<Long>) = mover.open(ids, collection?.title.orEmpty())

    /** Moves [ids] into the folder the sheet confirms, then ends the selection. */
    fun confirmMove(ids: List<Long>) = mover.confirm(ids, emptyList()) {
        onEvent(CollectionEvent.ClearSelection)
    }

    /** Deletes the selected bookmarks [ids], keeps them for the undo, and ends the selection. */
    fun deleteSelected(ids: List<Long>) {
        viewModelScope.launch(dispatcher) {
            deletedBookmarks.value = bookmarkRepository.getBookmarksById(ids)
            bookmarkRepository.deleteBookmark(ids.map { BookmarkId(it) }.toTypedArray())
        }
        onEvent(CollectionEvent.ClearSelection)
    }

    /** Deletes one swiped [bookmark] and keeps it for the undo. */
    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch(dispatcher) {
            deletedBookmarks.value = listOf(bookmark)
            bookmarkRepository.deleteBookmark(listOf(bookmark))
        }
    }

    /** The delete snackbar of [shown] closed, by Undo or by time: it does not come back. */
    fun deleteSnackbarDone(shown: List<Bookmark>) {
        deletedBookmarks.compareAndSet(shown, emptyList())
    }

    /** Brings back the [bookmarks] deleted last. */
    fun undoDelete(bookmarks: List<Bookmark>) {
        viewModelScope.launch(dispatcher) { bookmarkRepository.addBookmarks(bookmarks) }
    }

    fun trackBookmarkOpen(bookmark: Bookmark) {
        bookmarkRepository.incrementOpenCount(bookmark.rawUrl)
    }
}

/** What a person does in a smart collection. */
sealed interface CollectionEvent {
    /** Taps bookmark [id] in selection mode; [isSelected] is whether it was selected before. */
    data class SelectBookmark(val id: Long, val isSelected: Boolean) : CollectionEvent
    data object ToggleSelectionMode : CollectionEvent
    data object ClearSelection : CollectionEvent

    /** Long-presses bookmark [id]: selection starts with that row selected. */
    data class EnterSelection(val id: Long) : CollectionEvent
}

data class SmartCollectionUiState(
    val selectedBookmarks: Set<Long> = emptySet(),
    val isSelectionMode: Boolean = false,
    val deletedBookmarks: List<Bookmark> = emptyList()
)

package xyz.graphitenerd.tassel.screens.collections

import androidx.appstate.transform.transform
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.ui.state.LongListSaver
import xyz.graphitenerd.tassel.ui.state.transformContainer

/** One smart collection, with a selection of its own that Recents never sees. */
@HiltViewModel(assistedFactory = SmartCollectionViewModel.Factory::class)
class SmartCollectionViewModel @AssistedInject constructor(
    private val bookmarkRepository: IBookmarkRepository,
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

    private val events = Channel<CollectionEvent>(Channel.UNLIMITED)

    val uiState: State<SmartCollectionUiState> = transform(
        initialValue = SmartCollectionUiState(),
        scope = viewModelScope,
        container = savedStateHandle.transformContainer("collection"),
        dispatcher = dispatcher
    ) {
        var selected by rememberSaveable(stateSaver = LongListSaver) { mutableStateOf(emptyList()) }
        var selectionMode by rememberSaveable { mutableStateOf(false) }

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
                        selected = emptyList()
                        selectionMode = false
                    }
                }
            }
        }

        SmartCollectionUiState(selectedBookmarks = selected, isSelectionMode = selectionMode)
    }

    fun onEvent(event: CollectionEvent) {
        events.trySend(event)
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch(dispatcher) {
            bookmarkRepository.deleteBookmark(listOf(bookmark))
        }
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
}

data class SmartCollectionUiState(
    val selectedBookmarks: List<Long> = emptyList(),
    val isSelectionMode: Boolean = false
)

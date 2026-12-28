package xyz.graphitenerd.tassel.screens.folders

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
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.ui.DeleteController
import xyz.graphitenerd.tassel.ui.DeleteNotice
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.FolderMoveController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderRowUi
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.HOME_CRUMB
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord
import xyz.graphitenerd.tassel.ui.foldersheet.UndoFallback
import xyz.graphitenerd.tassel.ui.foldersheet.folderPath
import xyz.graphitenerd.tassel.ui.foldersheet.folderRows
import xyz.graphitenerd.tassel.ui.state.LongSetSaver
import xyz.graphitenerd.tassel.ui.state.transformContainer

/** One level of Folders: each folder the person opens is its own entry with its own ViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = FolderViewModel.Factory::class)
class FolderViewModel @AssistedInject constructor(
    private val bookmarkRepository: IBookmarkRepository,
    private val folderRepository: IFolderRepository,
    private val coroutineDispatcher: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    @Assisted folderId: Long = HOME_FOLDER_ID
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(folderId: Long): FolderViewModel
    }

    /** The folder on screen; the lists below follow it. */
    private val currentFolderIdFlow = MutableStateFlow(folderId)

    val currentFolderId: Long
        get() = currentFolderIdFlow.value

    /** The last folder seen on screen, so a folder deleted under it can fall back to its parent. */
    private var lastShownFolder: BookmarkFolder? = null

    private val _goneTo = MutableStateFlow<Long?>(null)

    /**
     * The folder to show instead once the folder on screen was deleted (by sync, say): its parent,
     * or Home. The navigation replaces this screen's entry with it, so the back stack names the
     * folder on screen.
     */
    val goneTo: StateFlow<Long?> = _goneTo.asStateFlow()

    /** The folder on screen. When it is deleted (by sync, say) the screen moves to its parent, or Home. */
    val currentFolder: StateFlow<BookmarkFolder?> = currentFolderIdFlow
        .flatMapLatest { id -> folderRepository.observeFolder(id).map { id to it } }
        .flowOn(coroutineDispatcher)
        .onEach { (id, folder) ->
            if (id != currentFolderIdFlow.value) return@onEach
            if (folder != null) {
                lastShownFolder = folder
            } else if (id != HOME_FOLDER_ID) {
                val parent = lastShownFolder?.takeIf { it.id == id }?.parentId ?: HOME_FOLDER_ID
                _goneTo.value = parent
                refreshScreen(parent)
            }
        }
        .map { (_, folder) -> folder }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Grows with each retry, so a retry subscribes to the lists again. */
    private val retryTrigger = MutableStateFlow(0)

    /** The last path shown, kept while the next folder loads or when its path cannot be read. */
    @Volatile
    private var lastPath: List<FolderCrumb> = listOf(HOME_CRUMB)

    /**
     * Everything the Folders list draws: the path from Home, the subfolder rows with their counts,
     * the folder's bookmarks, and whether they are still loading or failed to load.
     */
    val listState: StateFlow<FolderListUi> = combine(currentFolderIdFlow, retryTrigger) { id, _ ->
        id
    }
        .flatMapLatest { id ->
            combine(
                folderRepository.observeFolderSummaries(id).map { folderRows(it) },
                bookmarkRepository.getBookmarksByFolders(id),
                // A write to another folder emits the same row again: the path is walked only
                // when this folder itself changed.
                folderRepository.observeFolder(id).distinctUntilChanged()
                    .map { folderPath(folderRepository, id) }
            ) { rows, marks, path ->
                FolderListUi(path = path ?: lastPath, rows = rows, bookmarks = marks)
            }
                .onEach { lastPath = it.path }
                .onStart { emit(FolderListUi(path = lastPath, loading = true)) }
                .catch { emit(FolderListUi(path = lastPath, error = true)) }
        }
        .flowOn(coroutineDispatcher)
        .stateIn(viewModelScope, SharingStarted.Eagerly, FolderListUi(loading = true))

    private val selectionEvents = Channel<FolderEvent>(Channel.UNLIMITED)

    /**
     * The selected folders and bookmarks and selection mode, saved with the entry so they come back
     * after rotation and after the system closes the app.
     */
    val selection: State<FolderSelection> = transform(
        initialValue = FolderSelection(),
        scope = viewModelScope,
        container = savedStateHandle.transformContainer("folders"),
        dispatcher = coroutineDispatcher
    ) {
        var folders by rememberSaveable(stateSaver = LongSetSaver) { mutableStateOf(emptySet()) }
        var bookmarks by rememberSaveable(stateSaver = LongSetSaver) {
            mutableStateOf(emptySet())
        }
        var selectionMode by rememberSaveable { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            for (event in selectionEvents) {
                when (event) {
                    is FolderEvent.ToggleFolder ->
                        folders =
                            if (event.id in folders) folders - event.id else folders + event.id

                    is FolderEvent.ToggleBookmark ->
                        bookmarks =
                            if (event.id in
                                bookmarks
                            ) {
                                bookmarks - event.id
                            } else {
                                bookmarks + event.id
                            }

                    FolderEvent.EnterSelectionMode -> selectionMode = true

                    FolderEvent.ClearSelection -> {
                        folders = emptySet()
                        bookmarks = emptySet()
                        selectionMode = false
                    }

                    is FolderEvent.Select -> {
                        folders = event.folders.toSet()
                        bookmarks = event.bookmarks.toSet()
                        selectionMode = true
                    }
                }
                // Selection mode ends when the last item is deselected.
                if (event is FolderEvent.ToggleFolder || event is FolderEvent.ToggleBookmark) {
                    if (folders.isEmpty() && bookmarks.isEmpty()) selectionMode = false
                }
            }
        }

        FolderSelection(folders, bookmarks, selectionMode)
    }

    /** The deletes of this folder and their Undo. */
    private val deletes =
        DeleteController(bookmarkRepository, viewModelScope, coroutineDispatcher)

    /** The message of the last delete, until it closes. */
    val deleteNotice: StateFlow<DeleteNotice?> = deletes.notice

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    /** The folder sheet that Recents and Folders share; only one of them shows it at a time. */
    private val mover =
        FolderMoveController(bookmarkRepository, folderRepository, viewModelScope, coroutineDispatcher)
    val folderSheet = mover.sheet

    init {
        addCloseable(deletes)
        viewModelScope.launch {
            folderSheet.created.collect {
                _snackbarMessage.value = "Folder created"
            }
        }
        viewModelScope.launch {
            bookmarkRepository.emptied.drop(1).collect { clearSnackbarMessage() }
        }
    }

    /** Shows folder [id]; the lists and the folder follow it. */
    fun refreshScreen(id: Long) {
        currentFolderIdFlow.value = id
    }

    fun deleteBookmark(bookmark: Bookmark) = deletes.delete(listOf(bookmark.id))

    /** The message [shown] closed, by Undo or by time: it does not come back. */
    fun deleteSnackbarDone(shown: DeleteNotice) = deletes.done(shown)

    fun onEvent(event: FolderEvent) {
        selectionEvents.trySend(event)
    }

    /**
     * Selects every row of the folder on screen. The folder list pane of a wide window shows no
     * bookmarks, so there [withBookmarks] is false and none is taken.
     */
    fun selectAll(withBookmarks: Boolean) {
        val list = listState.value
        val bookmarks = if (withBookmarks) list.bookmarks else emptyList()
        if (list.rows.isEmpty() && bookmarks.isEmpty()) return
        onEvent(FolderEvent.Select(list.rows.map { it.id }, bookmarks.map { it.id }))
    }

    /**
     * Deletes the selected folders and bookmarks in one step, and ends the selection. What is in a
     * folder moves up to its parent.
     */
    fun deleteSelectedItems() {
        val selected = selection.value
        deletes.delete(selected.bookmarks.toList(), selected.folders.toList())
        onEvent(FolderEvent.ClearSelection)
    }

    /** Brings back what [deletion] took. */
    fun undoDelete(deletion: Deletion) = deletes.undo(deletion)

    /**
     * Moves the selected folders and bookmarks into the folder the sheet confirms, then clears the
     * selection.
     */
    fun moveSelectedItems() {
        confirmMove(selection.value.bookmarks.toList(), selection.value.folders.toList()) {
            onEvent(FolderEvent.ClearSelection)
        }
    }

    /** Opens the folder sheet to make a folder inside the folder on screen. */
    fun openCreateSheet() {
        folderSheet.open(FolderSheetMode.Create, currentFolderId)
    }

    /** Counts an open of [bookmark] and marks it read, so it leaves Read later. */
    fun trackBookmarkOpen(bookmark: Bookmark) {
        bookmarkRepository.incrementOpenCount(bookmark.rawUrl)
    }

    fun clearSnackbarMessage() {
        _snackbarMessage.value = null
    }

    /** Opens the folder sheet to move [bookmarkIds] (and [folderIds]) away from [fromLabel]. */
    fun openMoveSheet(
        bookmarkIds: List<Long>,
        fromLabel: String,
        folderIds: Set<Long> = emptySet()
    ) = mover.open(bookmarkIds, fromLabel, folderIds)

    /**
     * Moves [bookmarkIds] and [folderIds] into the folder the sheet confirms. Items already there
     * stay as they are; with nothing to move the sheet just closes. A failure keeps the sheet open
     * with an error and moves no bookmark. [onDone] runs after a successful move.
     */
    fun confirmMove(bookmarkIds: List<Long>, folderIds: List<Long>, onDone: () -> Unit) =
        mover.confirm(bookmarkIds, folderIds, onDone)

    /** The last move, shown in a snackbar with Undo until it closes. */
    val lastMove: StateFlow<MoveRecord?> = mover.lastMove

    /** The last undo that sent bookmarks to Home because their folder is gone. */
    val undoFallback: StateFlow<UndoFallback?> = mover.undoFallback

    /** Puts each item of [record] back where it was. */
    fun undoMove(record: MoveRecord) = mover.undo(record)

    /** The move snackbar closed without an undo. */
    fun moveSnackbarDone() = mover.clearLastMove()

    /** Loads the folder's lists again after they failed to load. */
    fun retry() {
        retryTrigger.value++
    }
}

/**
 * The Folders list of one folder: the [path] from Home to it, its subfolder [rows], its
 * [bookmarks], and whether they are [loading] or failed to load ([error]).
 */
data class FolderListUi(
    val path: List<FolderCrumb> = listOf(HOME_CRUMB),
    val rows: List<FolderRowUi> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false
) {
    /** The folder on screen. */
    val here: FolderCrumb get() = path.lastOrNull() ?: HOME_CRUMB

    /** The folder above the one on screen, where Up goes; null at Home. */
    val parent: FolderCrumb? get() = path.getOrNull(path.size - 2)

    /** Loaded, with no subfolder and no bookmark. */
    val isEmpty: Boolean get() = !loading && !error && rows.isEmpty() && bookmarks.isEmpty()
}

/** What a person does with the selection in Folders. */
sealed interface FolderEvent {
    data class ToggleFolder(val id: Long) : FolderEvent
    data class ToggleBookmark(val id: Long) : FolderEvent
    data object EnterSelectionMode : FolderEvent
    data object ClearSelection : FolderEvent
    data class Select(val folders: List<Long>, val bookmarks: List<Long>) : FolderEvent
}

/** The selection of one Folders entry. */
data class FolderSelection(
    val folders: Set<Long> = emptySet(),
    val bookmarks: Set<Long> = emptySet(),
    val isSelectionMode: Boolean = false
)

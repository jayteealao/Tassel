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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.DeletedFolderWithBookmarks
import xyz.graphitenerd.tassel.ui.foldersheet.FolderMoveController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.ui.state.LongListSaver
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

    /** The subfolders of the folder on screen, again each time a folder changes. */
    val folders: StateFlow<List<BookmarkFolder>> = currentFolderIdFlow
        .flatMapLatest { folderRepository.observeChildFolders(it) }
        .flowOn(coroutineDispatcher)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The bookmarks of the folder on screen, again each time a bookmark changes. */
    val bookmarks: StateFlow<List<Bookmark>> = currentFolderIdFlow
        .flatMapLatest { bookmarkRepository.getBookmarksByFolders(it) }
        .flowOn(coroutineDispatcher)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The last folder seen on screen, so a folder deleted under it can fall back to its parent. */
    private var lastShownFolder: BookmarkFolder? = null

    /** The folder on screen. When it is deleted (by sync, say) the screen moves to its parent, or Home. */
    val currentFolder: StateFlow<BookmarkFolder?> = currentFolderIdFlow
        .flatMapLatest { id -> folderRepository.observeFolder(id).map { id to it } }
        .flowOn(coroutineDispatcher)
        .onEach { (id, folder) ->
            if (id != currentFolderIdFlow.value) return@onEach
            if (folder != null) {
                lastShownFolder = folder
            } else if (id != HOME_FOLDER_ID) {
                val parent = lastShownFolder?.takeIf { it.id == id }?.parentId
                refreshScreen(parent ?: HOME_FOLDER_ID)
            }
        }
        .map { (_, folder) -> folder }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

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
        var folders by rememberSaveable(stateSaver = LongListSaver) { mutableStateOf(emptyList()) }
        var bookmarks by rememberSaveable(stateSaver = LongListSaver) {
            mutableStateOf(emptyList())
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

                    FolderEvent.ToggleSelectionMode -> selectionMode = !selectionMode

                    FolderEvent.EnterSelectionMode -> selectionMode = true

                    FolderEvent.ClearSelection -> {
                        folders = emptyList()
                        bookmarks = emptyList()
                        selectionMode = false
                    }

                    is FolderEvent.Select -> {
                        folders = event.folders
                        bookmarks = event.bookmarks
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

    private val _deletedFolders: MutableStateFlow<List<DeletedFolderWithBookmarks>> =
        MutableStateFlow(emptyList())
    private val _deletedBookmarks: MutableStateFlow<List<Bookmark>> =
        MutableStateFlow(emptyList())

    val deletedFolders: StateFlow<List<DeletedFolderWithBookmarks>> = _deletedFolders.asStateFlow()
    val deletedBookmarks: StateFlow<List<Bookmark>> = _deletedBookmarks.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    /** The folder sheet that Recents and Folders share; only one of them shows it at a time. */
    val folderSheet = FolderSheetController(folderRepository, viewModelScope, coroutineDispatcher)

    private val mover =
        FolderMoveController(
            bookmarkRepository,
            folderRepository,
            folderSheet,
            viewModelScope,
            coroutineDispatcher
        )

    init {
        viewModelScope.launch {
            folderSheet.created.collect {
                _snackbarMessage.value = "Folder created"
                refreshScreen(currentFolderId)
            }
        }
    }

    /** Shows folder [id]; the lists and the folder follow it. */
    fun refreshScreen(id: Long) {
        currentFolderIdFlow.value = id
    }

    fun insertFolder(folder: BookmarkFolder) {
        viewModelScope.launch(coroutineDispatcher) {
            folderRepository.insertFolder(folder)
        }
    }

    var deletedBookmark: MutableStateFlow<Bookmark?> = MutableStateFlow(null)
        private set

    fun deleteBookmark(bookmark: Bookmark) {
        deletedBookmark.value = bookmark
        viewModelScope.launch(coroutineDispatcher) {
            bookmarkRepository.deleteBookmark(listOf(bookmark))
        }
    }

    fun addBookmark(bookmark: Bookmark) {
        viewModelScope.launch(coroutineDispatcher) {
            bookmarkRepository.addBookmark(bookmark)
        }
    }

    fun syncFoldersToCloud() = folderRepository.syncFoldersToCloud()

    fun saveAndSync(folder: BookmarkFolder) {
        viewModelScope.launch(coroutineDispatcher) {
            folderRepository.saveAndSyncFolder(folder)
        }
    }

    // ========== Multiselect Functions ==========

    /**
     * Toggle the multiselect state of a folder.
     */
    fun toggleMultiSelectFolder(folderId: Long) = onEvent(FolderEvent.ToggleFolder(folderId))

    /**
     * Toggle the multiselect state of a bookmark.
     */
    fun toggleMultiSelectBookmark(bookmarkId: Long) =
        onEvent(FolderEvent.ToggleBookmark(bookmarkId))

    /**
     * Toggle selection mode on/off.
     */
    fun toggleSelectionMode() = onEvent(FolderEvent.ToggleSelectionMode)

    /**
     * Enter selection mode.
     */
    fun enterSelectionMode() = onEvent(FolderEvent.EnterSelectionMode)

    /**
     * Clear all selections and exit selection mode.
     */
    fun clearAllSelections() = onEvent(FolderEvent.ClearSelection)

    fun onEvent(event: FolderEvent) {
        selectionEvents.trySend(event)
    }

    /**
     * Select all folders and bookmarks in the current folder.
     */
    fun selectAllInCurrentFolder() {
        viewModelScope.launch(coroutineDispatcher) {
            val currentFolders = folderRepository.getFoldersByParentId(currentFolderId)
            val currentBookmarks = bookmarkRepository.getBookmarksByFolderId(currentFolderId)

            onEvent(
                FolderEvent.Select(
                    currentFolders.map {
                        it.id
                    },
                    currentBookmarks.map { it.id }
                )
            )
        }
    }

    /**
     * Delete selected folders and bookmarks with undo support.
     */
    fun deleteSelectedItems() {
        viewModelScope.launch(coroutineDispatcher) {
            val deletedFoldersList = mutableListOf<DeletedFolderWithBookmarks>()
            val deletedBookmarksList = mutableListOf<Bookmark>()

            // Delete folders (with validation - skip HOME folder)
            val selected = selection.value
            selected.folders.forEach { folderId ->
                if (folderId == 1L) return@forEach // Skip HOME folder

                val folder = folderRepository.getFolderById(folderId)
                val bookmarks = bookmarkRepository.getBookmarksByFolderId(folderId)

                // Move bookmarks to parent folder (skip if parent is null)
                folder.parentId?.let { parentId ->
                    bookmarks.forEach { bookmark ->
                        launch(coroutineDispatcher) {
                            bookmarkRepository.updateBookmarkFolder(bookmark.id, parentId)
                        }
                    }
                }

                folderRepository.deleteFolderById(folderId)
                deletedFoldersList.add(
                    DeletedFolderWithBookmarks(folder, bookmarks, folder.parentId)
                )
            }

            // Delete bookmarks
            selected.bookmarks.forEach { bookmarkId ->
                val bookmark = bookmarkRepository.getBookmarkById(bookmarkId)
                bookmarkRepository.deleteBookmark(listOf(bookmark))
                deletedBookmarksList.add(bookmark)
            }

            _deletedFolders.value = deletedFoldersList
            _deletedBookmarks.value = deletedBookmarksList

            clearAllSelections()
        }
    }

    /**
     * Undo the last delete operation.
     */
    fun undoDelete() {
        viewModelScope.launch(coroutineDispatcher) {
            // Restore folders
            _deletedFolders.value.forEach { deleted ->
                // Insert folder with id=0 to get auto-generated ID
                folderRepository.insertFolder(deleted.folder.copy(id = 0))
                // Get the newly inserted folder by name and parentId
                val restoredFolder = folderRepository.getFolderByName(deleted.folder.name)
                // Restore bookmarks to the newly created folder
                deleted.bookmarks.forEach { bookmark ->
                    bookmarkRepository.updateBookmarkFolder(bookmark.id, restoredFolder.id)
                }
            }

            // Restore bookmarks
            _deletedBookmarks.value.forEach { bookmark ->
                bookmarkRepository.addBookmark(bookmark)
            }

            _deletedFolders.value = emptyList()
            _deletedBookmarks.value = emptyList()
        }
    }

    /**
     * Moves the selected folders and bookmarks into the folder the sheet confirms, then clears the
     * selection and reloads the folder on screen.
     */
    fun moveSelectedItems() {
        confirmMove(selection.value.bookmarks, selection.value.folders) {
            clearAllSelections()
            refreshScreen(currentFolderId)
        }
    }

    /** Opens the folder sheet to make a folder inside the folder on screen. */
    fun openCreateSheet() {
        folderSheet.open(FolderSheetMode.Create(standalone = true), currentFolderId)
    }

    fun clearSnackbarMessage() {
        _snackbarMessage.value = null
    }

    // ========== End Multiselect Functions ==========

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
}

/** What a person does with the selection in Folders. */
sealed interface FolderEvent {
    data class ToggleFolder(val id: Long) : FolderEvent
    data class ToggleBookmark(val id: Long) : FolderEvent
    data object ToggleSelectionMode : FolderEvent
    data object EnterSelectionMode : FolderEvent
    data object ClearSelection : FolderEvent
    data class Select(val folders: List<Long>, val bookmarks: List<Long>) : FolderEvent
}

/** The selection of one Folders entry. */
data class FolderSelection(
    val folders: List<Long> = emptyList(),
    val bookmarks: List<Long> = emptyList(),
    val isSelectionMode: Boolean = false
)

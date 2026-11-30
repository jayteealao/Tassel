package xyz.graphitenerd.tassel.screens.folders

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.DeletedFolderWithBookmarks
import xyz.graphitenerd.tassel.model.MovedFolderState
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.ui.foldersheet.SheetError

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FolderViewModel @Inject constructor(
    private val bookmarkRepository: IBookmarkRepository,
    private val folderRepository: IFolderRepository,
    private val coroutineDispatcher: CoroutineDispatcher
) : ViewModel() {

    /** The folder on screen; the lists below follow it. */
    private val currentFolderIdFlow = MutableStateFlow(HOME_FOLDER_ID)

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

    // Multiselect state - declared before init to ensure proper initialization order
    private val _isSelectionMode: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val _selectedFolders: MutableStateFlow<List<Long>> = MutableStateFlow(emptyList())
    private val _selectedBookmarks: MutableStateFlow<List<Long>> = MutableStateFlow(emptyList())
    private val _deletedFolders: MutableStateFlow<List<DeletedFolderWithBookmarks>> =
        MutableStateFlow(emptyList())
    private val _deletedBookmarksForUndo: MutableStateFlow<List<Bookmark>> =
        MutableStateFlow(emptyList())
    private val _movedFolders: MutableStateFlow<MovedFolderState?> = MutableStateFlow(null)

    // Public multiselect state exposure
    val selectedFolders: StateFlow<List<Long>> = _selectedFolders.asStateFlow()
    val selectedBookmarks: StateFlow<List<Long>> = _selectedBookmarks.asStateFlow()
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()
    val deletedFolders: StateFlow<List<DeletedFolderWithBookmarks>> = _deletedFolders.asStateFlow()
    val deletedBookmarks: StateFlow<List<Bookmark>> = _deletedBookmarksForUndo.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    /** The folder sheet that Recents and Folders share; only one of them shows it at a time. */
    val folderSheet = FolderSheetController(folderRepository, viewModelScope, coroutineDispatcher)

    init {
        viewModelScope.launch {
            folderSheet.created.collect {
                _snackbarMessage.value = "Folder created"
                refreshScreen(currentFolderId)
            }
        }

        // Auto-exit selection mode when all items deselected
        viewModelScope.launch(coroutineDispatcher) {
            combine(_selectedFolders, _selectedBookmarks) {
                    folders: List<Long>,
                    bookmarks: List<Long>
                ->
                folders.isEmpty() && bookmarks.isEmpty()
            }.collect { allDeselected ->
                if (allDeselected && _isSelectionMode.value) {
                    _isSelectionMode.value = false
                }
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
    fun toggleMultiSelectFolder(folderId: Long) {
        _selectedFolders.value = if (folderId in _selectedFolders.value) {
            _selectedFolders.value - folderId
        } else {
            _selectedFolders.value + folderId
        }
        updateSelectionModeFromSelection()
    }

    /**
     * Toggle the multiselect state of a bookmark.
     */
    fun toggleMultiSelectBookmark(bookmarkId: Long) {
        _selectedBookmarks.value = if (bookmarkId in _selectedBookmarks.value) {
            _selectedBookmarks.value - bookmarkId
        } else {
            _selectedBookmarks.value + bookmarkId
        }
        updateSelectionModeFromSelection()
    }

    /**
     * Toggle selection mode on/off.
     */
    fun toggleSelectionMode() {
        _isSelectionMode.value = !_isSelectionMode.value
    }

    /**
     * Enter selection mode.
     */
    fun enterSelectionMode() {
        _isSelectionMode.value = true
    }

    /**
     * Clear all selections and exit selection mode.
     */
    fun clearAllSelections() {
        _selectedFolders.value = emptyList()
        _selectedBookmarks.value = emptyList()
        _isSelectionMode.value = false
    }

    /**
     * Update selection mode based on current selections.
     * Auto-exit selection mode when all items are deselected.
     */
    private fun updateSelectionModeFromSelection() {
        // Auto-exit is handled by the combine flow in init block
    }

    /**
     * Select all folders and bookmarks in the current folder.
     */
    fun selectAllInCurrentFolder() {
        viewModelScope.launch(coroutineDispatcher) {
            val currentFolders = folderRepository.getFoldersByParentId(currentFolderId)
            val currentBookmarks = bookmarkRepository.getBookmarksByFolderId(currentFolderId)

            _selectedFolders.value = currentFolders.map { folder -> folder.id }
            _selectedBookmarks.value = currentBookmarks.map { bookmark -> bookmark.id }
            _isSelectionMode.value = true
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
            _selectedFolders.value.forEach { folderId ->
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
            _selectedBookmarks.value.forEach { bookmarkId ->
                val bookmark = bookmarkRepository.getBookmarkById(bookmarkId)
                bookmarkRepository.deleteBookmark(listOf(bookmark))
                deletedBookmarksList.add(bookmark)
            }

            _deletedFolders.value = deletedFoldersList
            _deletedBookmarksForUndo.value = deletedBookmarksList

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
            _deletedBookmarksForUndo.value.forEach { bookmark ->
                bookmarkRepository.addBookmark(bookmark)
            }

            _deletedFolders.value = emptyList()
            _deletedBookmarksForUndo.value = emptyList()
        }
    }

    /**
     * Moves the selected folders and bookmarks into the folder the sheet confirms, then clears the
     * selection and reloads the folder on screen.
     */
    fun moveSelectedItems() {
        confirmMove(_selectedBookmarks.value, _selectedFolders.value) {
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

    private var moveJob: Job? = null

    /** Opens the folder sheet to move [bookmarkIds] (and [folderIds]) away from [fromLabel]. */
    fun openMoveSheet(
        bookmarkIds: List<Long>,
        fromLabel: String,
        folderIds: Set<Long> = emptySet()
    ) {
        folderSheet.open(
            FolderSheetMode.Move(
                count = bookmarkIds.size + folderIds.size,
                fromLabel = fromLabel,
                excludedFolderIds = folderIds
            ),
            HOME_FOLDER_ID
        )
    }

    /**
     * Moves [bookmarkIds] and [folderIds] into the folder the sheet confirms. Items already there
     * stay as they are; with nothing to move the sheet just closes. A failure keeps the sheet open
     * with an error and moves no bookmark. [onDone] runs after a successful move.
     */
    fun confirmMove(bookmarkIds: List<Long>, folderIds: List<Long>, onDone: () -> Unit) {
        val target = folderSheet.confirmTarget() ?: return
        if (moveJob?.isActive == true) return
        folderSheet.clearError()
        moveJob = viewModelScope.launch {
            try {
                withContext(coroutineDispatcher) {
                    if (isInsideMovedFolders(target.id, folderIds)) return@withContext
                    val bookmarks = bookmarkRepository.getBookmarksById(bookmarkIds)
                        .filter { it.folderId != target.id }
                        .map { it.id }
                    val folders = folderIds
                        .filter { it != HOME_FOLDER_ID && it != target.id }
                        .map { folderRepository.getFolderById(it) }
                        .filter { it.parentId != target.id }
                    if (bookmarks.isNotEmpty()) {
                        bookmarkRepository.moveBookmarks(
                            bookmarks,
                            target.id
                        )
                    }
                    if (folders.isNotEmpty()) {
                        folderRepository.updateFolders(
                            folders.map {
                                it.copy(parentId = target.id)
                            }
                        )
                    }
                }
                folderSheet.dismiss()
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FolderViewModel", "move failed", e)
                folderSheet.showError(SheetError.MoveFailed)
            }
        }
    }

    /** True when [targetId] is one of [folderIds] or inside one of them, where a folder cannot move. */
    private suspend fun isInsideMovedFolders(targetId: Long, folderIds: List<Long>): Boolean {
        if (folderIds.isEmpty()) return false
        var id: Long? = targetId
        var depth = 0
        while (id != null && depth++ < 64) {
            if (id in folderIds) return true
            id = folderRepository.getFolderById(id).parentId
        }
        return false
    }
}

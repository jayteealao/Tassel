package xyz.graphitenerd.tassel.ui.foldersheet

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary

/**
 * Holds the state of the folder sheet: which folder it shows, what is picked, and the create form.
 * It is a plain class, so any screen state holder can own it; all database work runs on [dispatcher].
 */
class FolderSheetController(
    private val folders: IFolderRepository,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher
) {
    private val _state = MutableStateFlow(FolderSheetUiState())
    val state: StateFlow<FolderSheetUiState> = _state.asStateFlow()

    private val _created = MutableSharedFlow<BookmarkFolder>(extraBufferCapacity = 1)

    /** Each folder that the sheet creates, once it exists. */
    val created: SharedFlow<BookmarkFolder> = _created.asSharedFlow()

    private var loadJob: Job? = null

    /** The sheet's own events, wired to this controller. */
    val events = FolderSheetEvents(
        onDismiss = ::dismiss,
        onBrowse = { browse(it) },
        onPick = ::pick,
        onStartCreate = ::startCreate,
        onNameChange = ::onNameChange,
        onSubmitCreate = ::submitCreate,
        onCancelCreate = ::cancelCreate
    )

    /** Opens the sheet in [mode] at [startFolderId]. */
    fun open(mode: FolderSheetMode, startFolderId: Long = HOME_FOLDER_ID) {
        loadJob?.cancel()
        _state.value = FolderSheetUiState(
            visible = true,
            mode = mode,
            folderId = startFolderId,
            create = if (mode is FolderSheetMode.Create) CreateForm() else null
        )
        browse(startFolderId)
    }

    /**
     * Shows [folderId] and its subfolders; [pick] is picked once they load. The rows follow the
     * database: a folder added, renamed or deleted under this one shows at once, and when the
     * folder itself is deleted (by sync, say) the sheet moves to the crumb before it, or Home.
     */
    fun browse(folderId: Long, pick: Long? = null) {
        loadJob?.cancel()
        val previousPath = _state.value.path
        _state.update {
            it.copy(folderId = folderId, loading = true, pickedId = pick, error = null)
        }
        loadJob = scope.launch {
            try {
                val path = withContext(dispatcher) { resolvePath(folderId, previousPath) }
                val shownId = path.last().id
                _state.update { it.copy(folderId = shownId, path = path) }
                combine(
                    folders.observeFolder(shownId),
                    folders.observeFolderSummaries(shownId)
                ) { folder, summaries -> (folder != null) to toRows(summaries) }
                    .flowOn(dispatcher)
                    .collect { (exists, rows) ->
                        if (!exists && shownId != HOME_FOLDER_ID) {
                            val back = path.dropLast(1).lastOrNull()?.id ?: HOME_FOLDER_ID
                            browse(back, _state.value.pickedId)
                            return@collect
                        }
                        _state.update { current ->
                            current.copy(
                                rows = rows,
                                loading = false,
                                pickedId = current.pickedId?.takeIf { id ->
                                    rows.any { it.id == id }
                                }
                            )
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(rows = emptyList(), loading = false, error = SheetError.LoadFailed)
                }
            }
        }
    }

    /** Loads the sheet's folder again after a failed load. */
    fun retryLoad() = browse(_state.value.folderId, _state.value.pickedId)

    /** Picks [folderId], or clears the pick when it is already picked. */
    fun pick(folderId: Long) {
        _state.update { it.copy(pickedId = if (it.pickedId == folderId) null else folderId) }
    }

    /** Switches to create mode for the sheet's folder, remembering the mode to come back to. */
    fun startCreate() {
        _state.update { current ->
            val back = current.mode.takeIf { it !is FolderSheetMode.Create }
            current.copy(
                mode = FolderSheetMode.Create(standalone = back == null),
                returnMode = back,
                create = CreateForm(),
                error = null
            )
        }
    }

    fun onNameChange(name: String) {
        _state.update { it.copy(create = it.create?.copy(name = name, error = null)) }
    }

    /** Leaves create mode: back to the mode it came from, or closes a sheet opened only to create. */
    fun cancelCreate() {
        val current = _state.value
        if (current.returnMode == null) {
            dismiss()
        } else {
            _state.update { it.copy(mode = it.returnMode, returnMode = null, create = null) }
        }
    }

    /**
     * Creates the named folder in the sheet's folder. A blank name or one that a sibling already has
     * is refused with a message. On success the sheet returns to its earlier mode at the same folder
     * with the new folder picked, or closes when it was opened only to create.
     */
    fun submitCreate() {
        val current = _state.value
        val form = current.create ?: return
        if (form.saving) return
        val name = form.name.trim()
        if (name.isEmpty()) {
            setCreateForm(form.copy(error = FolderSheetCopy.NAME_REQUIRED))
            return
        }
        val parent = current.here
        setCreateForm(form.copy(error = null, saving = true))
        scope.launch {
            try {
                val taken = withContext(dispatcher) {
                    folders.getFoldersByParentId(parent.id).any {
                        it.name.trim().equals(name, ignoreCase = true)
                    }
                }
                if (taken) {
                    setCreateForm(
                        form.copy(
                            error = FolderSheetCopy.duplicateName(parent.label, name),
                            saving = false
                        )
                    )
                    return@launch
                }
                val folder = withContext(dispatcher) { folders.createFolder(name, parent.id) }
                _created.emit(folder)
                val after = _state.value
                if (after.returnMode == null) {
                    dismiss()
                } else {
                    _state.update {
                        it.copy(mode = it.returnMode, returnMode = null, create = null)
                    }
                    browse(parent.id, pick = folder.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setCreateForm(
                    form.copy(error = "Couldn’t create the folder. Try again.", saving = false)
                )
            }
        }
    }

    /** The folder that confirm acts on, or null when confirm is disabled. */
    fun confirmTarget(): FolderCrumb? = _state.value.confirmTarget

    fun showError(error: SheetError) {
        _state.update { it.copy(error = error) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun dismiss() {
        loadJob?.cancel()
        _state.value = FolderSheetUiState()
    }

    private fun setCreateForm(form: CreateForm) {
        _state.update { it.copy(create = form) }
    }

    /** The path from Home to [folderId]. A folder that no longer exists falls back to its parent, then Home. */
    private suspend fun resolvePath(
        folderId: Long,
        previousPath: List<FolderCrumb>
    ): List<FolderCrumb> = pathTo(folderId)
        ?: previousPath.takeWhile { it.id != folderId }.lastOrNull()?.let { pathTo(it.id) }
        ?: pathTo(HOME_FOLDER_ID)
        ?: listOf(FolderCrumb(HOME_FOLDER_ID, FolderSheetCopy.HOME))

    /** The rows of [summaries], without the folders that the sheet's move excludes. */
    private fun toRows(summaries: List<FolderSummary>): List<FolderRowUi> {
        val excluded = (_state.value.mode as? FolderSheetMode.Move)?.excludedFolderIds
            ?: (_state.value.returnMode as? FolderSheetMode.Move)?.excludedFolderIds
            ?: emptySet()
        return summaries
            .filterNot { it.id in excluded }
            .map { summary ->
                FolderRowUi(
                    id = summary.id,
                    label = FolderSheetCopy.displayName(summary.id, summary.name),
                    untitled = FolderSheetCopy.isUntitled(summary.id, summary.name),
                    countLine = FolderSheetCopy.countLine(
                        summary.bookmarkCount,
                        summary.folderCount
                    ),
                    hasSubfolders = summary.folderCount > 0
                )
            }
    }

    /** The crumbs from Home down to [folderId], or null when that folder does not exist. */
    private suspend fun pathTo(folderId: Long): List<FolderCrumb>? {
        val crumbs = ArrayDeque<FolderCrumb>()
        var id: Long? = folderId
        while (id != null && crumbs.size < MAX_DEPTH) {
            val folder = try {
                folders.getFolderById(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return null
            }
            crumbs.addFirst(
                FolderCrumb(folder.id, FolderSheetCopy.displayName(folder.id, folder.name))
            )
            id = folder.parentId
        }
        return crumbs.toList()
    }

    private companion object {
        const val MAX_DEPTH = 64
    }
}

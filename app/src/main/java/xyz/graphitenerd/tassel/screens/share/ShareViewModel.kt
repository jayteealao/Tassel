package xyz.graphitenerd.tassel.screens.share

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.ui.bookmarkHost
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode

/** How long the share card waits for a page's preview before it shows "Preview unavailable". */
const val PREVIEW_TIMEOUT_MS = 10_000L

private const val KEY_ID = "share_id"
private const val KEY_NEW = "share_new"
private const val KEY_PREV_FOLDER = "share_prev_folder"
private const val KEY_UNDONE = "share_undone"

/**
 * Saves a shared link once, as soon as it is found, then fills in its preview.
 *
 * The save, the preview, the folder change, Undo and the cloud copy run in [appScope], not in
 * [viewModelScope], so leaving the sheet at once cannot cancel them. Each runs guarded: a failure
 * shows on the card and never reaches the shared app scope. [handle] keeps the saved id, so a
 * process that died with the sheet open shows the same bookmark again and writes nothing new.
 */
@HiltViewModel
class ShareViewModel @Inject constructor(
    private val bookmarks: IBookmarkRepository,
    private val folders: IFolderRepository,
    private val previewer: LinkPreviewer,
    private val dispatcher: CoroutineDispatcher,
    private val appScope: CoroutineScope,
    private val handle: SavedStateHandle
) : ViewModel() {

    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    /** The folder sheet that Change folder opens, in choose mode. */
    val folderSheet = FolderSheetController(folders, viewModelScope, dispatcher)

    /** One write at a time, so a folder chosen while the preview loads is not written over. */
    private val writes = Mutex()

    private var started = false
    private var closing = false
    private var saveJob: Job? = null
    private var previewJob: Job? = null

    /** The id of the saved bookmark, once it is stored. */
    private var savedId: Long? = null

    /** The folder the bookmark is in now. */
    private var folderId: Long = HOME_FOLDER_ID

    /** The bookmark as it was stored before this share, when the link was already saved. */
    private var stored: Bookmark? = null

    /** That bookmark as this card changed it last; null while it changed nothing. */
    private var changed: Bookmark? = null

    /**
     * Reads what was shared and saves its link. A second call on the same model (the activity
     * recreated) does nothing; after process death the saved bookmark is shown again.
     */
    fun start(sharedText: String?, data: String?) {
        if (started) return
        started = true
        if (handle.get<Long>(KEY_ID) != null) {
            restore()
            return
        }
        val link = findSharedLink(sharedText, data)
        if (link == null) {
            _state.value = ShareUiState(
                phase = SharePhase.NoLink,
                sharedText = sharedText.orEmpty().trim()
            )
            return
        }
        _state.update { it.copy(link = link) }
        save(link)
    }

    /** Saves the link again after a failed save. */
    fun retry() {
        val current = _state.value
        if (current.phase != SharePhase.SaveFailed || current.link.isEmpty()) return
        _state.update { it.copy(phase = SharePhase.Starting) }
        save(current.link)
    }

    /** Opens the folder sheet to choose another folder for the saved bookmark. */
    fun changeFolder() {
        if (savedId == null) return
        folderSheet.open(FolderSheetMode.Choose(nowLabel = _state.value.folderLabel), folderId)
    }

    /** Moves the saved bookmark to the folder picked in the sheet, and closes the sheet. */
    fun confirmFolder() {
        val target = folderSheet.confirmTarget() ?: return
        val id = savedId ?: return
        val before = folderId to _state.value.folderLabel
        folderId = target.id
        _state.update { it.copy(folderLabel = target.label) }
        folderSheet.dismiss()
        launchGuarded(
            onFailure = {
                folderId = before.first
                _state.update { it.copy(folderLabel = before.second) }
            }
        ) {
            writes.withLock {
                bookmarks.updateBookmarkFolder(id, target.id)
                changed = bookmarks.getBookmarkById(id)
            }
        }
    }

    /**
     * Takes the save back and closes the sheet: a new bookmark is deleted, and a link that was
     * already saved keeps its bookmark as it was before.
     */
    fun undo() {
        val id = savedId ?: return
        if (handle.get<Boolean>(KEY_UNDONE) == true) return
        previewJob?.cancel()
        handle[KEY_UNDONE] = true
        val wasNew = handle.get<Boolean>(KEY_NEW) ?: true
        val previousFolder = handle.get<Long>(KEY_PREV_FOLDER)
        launchGuarded {
            writes.withLock {
                val before = stored
                val after = changed
                when {
                    wasNew -> bookmarks.takeBackSave(id)
                    before != null ->
                        if (after != null) bookmarks.undoChanges(listOf(BookmarkChange(before, after)))

                    previousFolder != null -> bookmarks.updateBookmarkFolder(id, previousFolder)
                }
            }
        }
        close()
    }

    /**
     * Closes the sheet once. Unless the save was undone, the final bookmark is sent to the cloud
     * after its preview; signed out, or when that fails, it waits in the database.
     */
    fun close() {
        if (closing) return
        closing = true
        val save = saveJob
        launchGuarded {
            save?.join()
            if (savedId == null) return@launchGuarded
            if (handle.get<Boolean>(KEY_UNDONE) == true) return@launchGuarded
            previewJob?.join()
            bookmarks.sendToCloud()
        }
        _state.update { it.copy(closed = true) }
    }

    /** One write right after the parse, before any network: a link already saved is kept as is. */
    private fun save(link: String) {
        saveJob = launchGuarded(
            onFailure = { _state.update { it.copy(phase = SharePhase.SaveFailed, link = link) } }
        ) {
            val (row, existing) = writes.withLock {
                val existing = bookmarks.getBookmarkByUrl(link)
                val row = existing ?: Bookmark(
                    rawUrl = link,
                    url = link,
                    folderId = HOME_FOLDER_ID,
                    synced = false
                ).also { bookmarks.addBookmark(it) }
                row to existing
            }
            stored = existing
            savedId = row.id
            folderId = row.folderId ?: HOME_FOLDER_ID
            handle[KEY_ID] = row.id
            handle[KEY_NEW] = existing == null
            handle[KEY_PREV_FOLDER] = existing?.folderId
            val title = existing?.title?.takeIf { it.isNotBlank() }
            val label = labelOf(folderId)
            _state.update {
                it.copy(
                    phase = SharePhase.Saved,
                    link = link,
                    folderLabel = label,
                    host = bookmarkHost(row),
                    title = title,
                    preview = if (title != null) PreviewPhase.Ready else PreviewPhase.Loading
                )
            }
            if (title == null) enrich(row.id, link)
        }
    }

    /** Fills the saved bookmark in from the page's preview, or gives the preview up. */
    private fun enrich(id: Long, link: String) {
        previewJob = launchGuarded(onFailure = { setPreview(PreviewPhase.Unavailable) }) {
            val preview = withTimeoutOrNull(PREVIEW_TIMEOUT_MS) { previewer.preview(link) }
            if (preview == null) {
                setPreview(PreviewPhase.Unavailable)
                return@launchGuarded
            }
            val updated = writes.withLock {
                val current = bookmarks.getBookmarkById(id)
                current.copy(
                    url = preview.url ?: current.url,
                    title = current.title?.takeIf { it.isNotBlank() } ?: preview.title,
                    desc = preview.description ?: current.desc,
                    favIcon = preview.favicon ?: current.favIcon,
                    imageUrl = preview.thumbnail ?: current.imageUrl,
                    name = preview.name ?: current.name,
                    mediaType = preview.mediaType ?: current.mediaType
                ).also {
                    bookmarks.saveBookmark(it)
                    changed = bookmarks.getBookmarkById(id)
                }
            }
            val title = updated.title?.takeIf { it.isNotBlank() }
            _state.update {
                it.copy(
                    title = title,
                    host = bookmarkHost(updated),
                    preview = if (title != null) PreviewPhase.Ready else PreviewPhase.Unavailable
                )
            }
        }
    }

    /** Shows the bookmark saved before the process died, without fetching or writing again. */
    private fun restore() {
        val id = handle.get<Long>(KEY_ID) ?: return
        savedId = id
        if (handle.get<Boolean>(KEY_UNDONE) == true) {
            _state.update { it.copy(closed = true) }
            return
        }
        launchGuarded(onFailure = { _state.update { it.copy(closed = true) } }) {
            val row = bookmarks.getBookmarkById(id)
            folderId = row.folderId ?: HOME_FOLDER_ID
            val title = row.title?.takeIf { it.isNotBlank() }
            _state.value = ShareUiState(
                phase = SharePhase.Saved,
                link = row.rawUrl,
                folderLabel = labelOf(folderId),
                preview = if (title != null) PreviewPhase.Ready else PreviewPhase.Unavailable,
                title = title,
                host = bookmarkHost(row)
            )
        }
    }

    private fun setPreview(phase: PreviewPhase) {
        _state.update { it.copy(preview = phase) }
    }

    /** Home needs no read; another folder's name comes from a read that cannot fail the save. */
    private suspend fun labelOf(id: Long): String {
        if (id == HOME_FOLDER_ID) return FolderSheetCopy.HOME
        val name = try {
            folders.getFolderById(id).name
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return FolderSheetCopy.displayName(id, name)
    }

    /**
     * Runs [block] in the app scope, so it outlives this screen. Every failure goes to
     * [onFailure]; none reaches the shared scope, where it would end the app's other work.
     */
    private fun launchGuarded(
        onFailure: (Exception) -> Unit = {},
        block: suspend CoroutineScope.() -> Unit
    ): Job = appScope.launch(dispatcher) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The kind alone: the message can hold the link.
            Log.w("ShareViewModel", "Work on a shared link failed: ${e.javaClass.simpleName}")
            onFailure(e)
        }
    }
}

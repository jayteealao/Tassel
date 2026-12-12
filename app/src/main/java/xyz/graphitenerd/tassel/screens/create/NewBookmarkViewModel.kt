package xyz.graphitenerd.tassel.screens.create

import android.util.Log
import androidx.appstate.transform.transform
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.saket.unfurl.UnfurlResult
import me.saket.unfurl.Unfurler
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkMarker
import xyz.graphitenerd.tassel.model.EmptyBookmark
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.state.transformContainer
import xyz.graphitenerd.tassel.utils.OpenGraphunfurlExtension
import xyz.graphitenerd.tassel.utils.ogExtra

/**
 * Add and Edit Bookmark. [formRoute] says which: a new bookmark in a folder, or a stored one to
 * edit. The form is saved with the screen, so typed fields come back after rotation and after the
 * system closes the app; the route is applied only to a form that was not restored.
 */
@HiltViewModel(assistedFactory = NewBookmarkViewModel.Factory::class)
class NewBookmarkViewModel @AssistedInject constructor(
    private val bookmarkRepository: IBookmarkRepository,
    private val folderRepository: IFolderRepository,
    private val coroutineDispatcher: CoroutineDispatcher,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    @Assisted private val formRoute: TasselRoute? = null
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(formRoute: TasselRoute?): NewBookmarkViewModel
    }

    private var _bookmarkStateFlow: MutableStateFlow<BookmarkMarker> =
        MutableStateFlow(EmptyBookmark)
    val bookmarkStateFlow = _bookmarkStateFlow.asStateFlow()

    private val _uiState = MutableStateFlow(AddBookmarkUiState.Initial)
    val uiState = _uiState.asStateFlow()

    private val unfurler = Unfurler(
        extensions = listOf(OpenGraphunfurlExtension())
    )

    private val events = Channel<FormEvent>(Channel.UNLIMITED)

    /** True when the form opened to edit a stored bookmark, before that bookmark has loaded too. */
    val opensForEdit: Boolean = formRoute is TasselRoute.EditBookmark

    /**
     * The web link on the clipboard when Add opened empty, offered as "Paste link"; null when there
     * was none. Kept with the screen, so the offer stays after rotation.
     */
    val clipboardLink: StateFlow<String?> = savedStateHandle.getStateFlow(CLIPBOARD_LINK_KEY, null)

    /** Offers [text] as "Paste link" when it is a web link. */
    fun offerClipboardText(text: String?) {
        if (text != null && checkLink(text) is LinkCheck.Valid) {
            savedStateHandle[CLIPBOARD_LINK_KEY] = text
        }
    }

    /** The Link field. Its text is saved with the form, so it comes back after process death. */
    val addressField = TextFieldState()

    /** The Title field, saved with the form like [addressField]. */
    val titleField = TextFieldState()

    /** The folder sheet that picks where the bookmark is saved, and can make a folder for it. */
    val folderSheet = FolderSheetController(folderRepository, viewModelScope, coroutineDispatcher)

    /**
     * The form as saved with the screen. Its address and title are the fields' text as last copied,
     * which brings the text back after the process is recreated; [form] reads the fields directly.
     */
    private val savedForm: State<BookmarkFormState> = transform(
        initialValue = BookmarkFormState(),
        scope = viewModelScope,
        container = savedStateHandle.transformContainer("form"),
        dispatcher = coroutineDispatcher
    ) {
        var address by rememberSaveable { mutableStateOf("") }
        var title by rememberSaveable { mutableStateOf("") }
        var folderId by rememberSaveable { mutableStateOf(HOME_FOLDER_ID) }
        var folderLabel by rememberSaveable { mutableStateOf(FolderSheetCopy.HOME) }
        var editId by rememberSaveable { mutableStateOf(0L) }
        var started by rememberSaveable { mutableStateOf(false) }
        var loading by rememberSaveable { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (!started) {
                started = true
                when (formRoute) {
                    is TasselRoute.AddBookmark -> startNew(formRoute.folderId)
                    is TasselRoute.EditBookmark -> {
                        loading = true
                        loadBookmark(formRoute.bookmarkId)
                    }
                    else -> Unit
                }
            } else {
                // A restored form: its saved text goes back into the fields.
                addressField.setTextAndPlaceCursorAtEnd(address)
                titleField.setTextAndPlaceCursorAtEnd(title)
                // The process died while the bookmark loaded; nothing was typed, so load it again.
                if (loading && formRoute is TasselRoute.EditBookmark) {
                    loadBookmark(formRoute.bookmarkId)
                }
            }
            // The fields' text is copied into the saved form as it changes. The text is read again
            // when copied, since an event may have changed the fields since the change was seen.
            launch {
                snapshotFlow { addressField.text.toString() to titleField.text.toString() }
                    .collect {
                        address = addressField.text.toString()
                        title = titleField.text.toString()
                    }
            }
            for (event in events) {
                when (event) {
                    is FormEvent.AddressChanged ->
                        addressField.setTextAndPlaceCursorAtEnd(event.address)

                    is FormEvent.TitleChanged -> titleField.setTextAndPlaceCursorAtEnd(event.title)

                    is FormEvent.FolderChosen -> {
                        folderId = event.folderId
                        folderLabel = event.label
                    }

                    is FormEvent.Loaded -> {
                        editId = event.editId
                        addressField.setTextAndPlaceCursorAtEnd(event.address)
                        titleField.setTextAndPlaceCursorAtEnd(event.title)
                        address = event.address
                        title = event.title
                        folderId = event.folderId
                        folderLabel = event.folderLabel
                        loading = false
                    }

                    FormEvent.Reset -> {
                        addressField.clearText()
                        titleField.clearText()
                        address = ""
                        title = ""
                        loading = false
                        folderId = HOME_FOLDER_ID
                        folderLabel = FolderSheetCopy.HOME
                        editId = 0L
                    }
                }
            }
        }

        BookmarkFormState(address, title, folderId, folderLabel, editId, loading)
    }

    /**
     * The form: the saved form with the text the Link and Title fields show now. It is worked out
     * on every read and keeps no cached copy, so a read always sees the latest form. (A cached
     * derived state could keep an old form for good when it was read outside composition while the
     * form changed on another thread.) A read in composition still follows the saved form and both
     * fields.
     */
    val form: State<BookmarkFormState> = object : State<BookmarkFormState> {
        override val value: BookmarkFormState
            get() = savedForm.value.copy(
                address = addressField.text.toString(),
                title = titleField.text.toString()
            )
    }

    fun onEvent(event: FormEvent) {
        events.trySend(event)
    }

    /**
     * Fetches the page of the typed link for the Preview and, when the title is still blank, its
     * title. Text that is not a web link fetches nothing. A failed fetch keeps the link: the
     * Preview then shows the plain row.
     */
    fun fetchMetadataForUrl(text: String) {
        val link = checkLink(text) as? LinkCheck.Valid ?: return
        val url = link.url

        viewModelScope.launch(coroutineDispatcher) {
            _uiState.value = _uiState.value.copy(isFetchingMetadata = true)
            val formState = form.value
            val plainRow = Bookmark(
                rawUrl = url,
                url = url,
                title = formState.title.ifBlank { null },
                folderId = formState.folderId
            )
            try {
                val unfurlResult = unfurler.unfurl(url)
                val extra = unfurlResult?.ogExtra()

                if (unfurlResult != null) {
                    _bookmarkStateFlow.value = unfurlResult.toBookmarkMapper(url).apply {
                        name = extra?.name
                        mediaType = extra?.mediaType
                        folderId = formState.folderId
                    }

                    val fetchedTitle = unfurlResult.title
                    if (form.value.title.isBlank() && fetchedTitle != null) {
                        onEvent(FormEvent.TitleChanged(fetchedTitle))
                    }
                } else {
                    _bookmarkStateFlow.value = plainRow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("tassel", "Error fetching metadata", e)
                _bookmarkStateFlow.value = plainRow
            }
            _uiState.value = _uiState.value.copy(isFetchingMetadata = false)
        }
    }

    /**
     * Saves the form, then calls [onSuccess]. Nothing is saved while the link is blank or not a
     * web link, or while the bookmark to edit still loads. An edit keeps the stored page details
     * and saves the title, the folder and, when it changed, the link.
     */
    fun saveBookmarkForm(onSuccess: () -> Unit = {}) {
        val formState = form.value
        val link = formState.linkCheck as? LinkCheck.Valid
        if (!formState.canSave || link == null) return
        _uiState.value = _uiState.value.copy(isSaving = true, saveError = null)

        val currentFolderId = formState.folderId
        val currentTitle = formState.title.ifBlank { null }
        val url = link.url

        viewModelScope.launch(coroutineDispatcher) {
            try {
                if (formState.isEdit) {
                    // After a process death the stored bookmark is read again.
                    val stored = bookmarkStateFlow.value as? Bookmark
                        ?: bookmarkRepository.getBookmarkById(formState.editId)
                    val linkChanged = formState.address.trim() != stored.rawUrl
                    val moved = linkChanged && url != stored.rawUrl
                    // A bookmark is stored under its link: a link that another bookmark already
                    // has would overwrite that bookmark, so it is refused.
                    if (moved && bookmarkRepository.getBookmarkByUrl(url) != null) {
                        _uiState.value = _uiState.value.copy(isSaving = false, saveError = LINK_TAKEN)
                        return@launch
                    }
                    // The new row is saved before the old one goes, so a failed save loses nothing.
                    bookmarkRepository.saveAndSyncBookmark(
                        stored.copy(
                            rawUrl = if (linkChanged) url else stored.rawUrl,
                            url = if (linkChanged) url else stored.url,
                            title = currentTitle,
                            folderId = currentFolderId
                        )
                    )
                    if (moved) bookmarkRepository.deleteBookmark(listOf(stored))
                } else {
                    val preview = _bookmarkStateFlow.value as? Bookmark
                    val bookmark = if (preview != null && preview.rawUrl == url) {
                        preview.copy(
                            title = currentTitle ?: preview.title,
                            folderId = currentFolderId
                        )
                    } else {
                        val unfurlResult = runCatching { unfurler.unfurl(url) }
                            .onFailure { if (it is CancellationException) throw it }
                            .getOrNull()
                        val extra = unfurlResult?.ogExtra()
                        unfurlResult?.toBookmarkMapper(url)?.apply {
                            title = currentTitle ?: title
                            folderId = currentFolderId
                            name = extra?.name
                            mediaType = extra?.mediaType
                        } ?: Bookmark(
                            rawUrl = url,
                            url = url,
                            title = currentTitle,
                            folderId = currentFolderId
                        )
                    }
                    bookmarkRepository.saveAndSyncBookmark(bookmark)
                }
                _uiState.value = _uiState.value.copy(isSaving = false, bookmarkSaved = true)
                withContext(Dispatchers.Main) { onSuccess() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("tassel", "Error saving bookmark", e)
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    saveError = "Couldn’t save bookmark. Try again."
                )
            }
        }
    }

    fun clearSavedState() {
        _uiState.value = _uiState.value.copy(bookmarkSaved = false)
    }

    fun loadBookmark(id: Long) {
        viewModelScope.launch(coroutineDispatcher) {
            // The bookmark can be gone (deleted by a sync, or an Edit route restored after the
            // process died): the form says so and saves nothing, rather than ending the app.
            val loaded = try {
                bookmarkRepository.getBookmarkById(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(saveError = BOOKMARK_GONE)
                return@launch
            }
            // A folder that no longer exists means Home.
            val folder = try {
                folderRepository.getFolderById(loaded.folderId ?: HOME_FOLDER_ID)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                folderRepository.getFolderById(HOME_FOLDER_ID)
            }
            _bookmarkStateFlow.value = loaded
            onEvent(
                FormEvent.Loaded(
                    editId = id,
                    address = loaded.rawUrl,
                    title = loaded.title.orEmpty(),
                    folderId = folder.id,
                    folderLabel = FolderSheetCopy.displayName(folder.id, folder.name)
                )
            )
        }
    }

    /** Starts a new bookmark saved in [folderId]; a folder that no longer exists means Home. */
    fun startNew(folderId: Long) {
        viewModelScope.launch {
            val folder = withContext(coroutineDispatcher) {
                try {
                    folderRepository.getFolderById(folderId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            if (folder == null) {
                onEvent(FormEvent.FolderChosen(HOME_FOLDER_ID, FolderSheetCopy.HOME))
            } else {
                onEvent(
                    FormEvent.FolderChosen(
                        folder.id,
                        FolderSheetCopy.displayName(folder.id, folder.name)
                    )
                )
            }
        }
    }

    /** The name of the folder the bookmark saves in. */
    fun saveInLabel(): String = form.value.folderLabel

    /** Opens the folder sheet to choose where the bookmark is saved. */
    fun openChooseSheet() {
        folderSheet.open(FolderSheetMode.Choose(nowLabel = saveInLabel()), form.value.folderId)
    }

    /** Saves the bookmark in the folder the sheet confirms and closes the sheet. */
    fun confirmChoose() {
        val target = folderSheet.confirmTarget() ?: return
        onEvent(FormEvent.FolderChosen(target.id, target.label))
        folderSheet.dismiss()
    }

    fun resetForm() {
        onEvent(FormEvent.Reset)
        _bookmarkStateFlow.value = EmptyBookmark
    }

}

private fun UnfurlResult.toBookmarkMapper(rawUrl: String): Bookmark = Bookmark(
    rawUrl = rawUrl,
    url = this.url.toString(),
    title = this.title,
    desc = this.description,
    favIcon = this.favicon.toString(),
    imageUrl = this.thumbnail.toString()
)

private const val CLIPBOARD_LINK_KEY = "clipboardLink"

/** The save error of an edit whose new link is already saved as another bookmark. */
internal const val LINK_TAKEN = "That link is already saved as another bookmark."

/** The error of an edit whose bookmark no longer exists. */
internal const val BOOKMARK_GONE = "This bookmark is no longer saved. Go back to your bookmarks."

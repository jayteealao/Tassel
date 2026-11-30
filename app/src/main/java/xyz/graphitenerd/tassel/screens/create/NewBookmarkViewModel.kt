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
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.ui.FileTree
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.HOME_FOLDER_ID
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
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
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

    /** The Link field. Its text is saved with the form, so it comes back after process death. */
    val addressField = TextFieldState()

    /** The Title field, saved with the form like [addressField]. */
    val titleField = TextFieldState()

    /** The folder sheet that picks where the bookmark is saved, and can make a folder for it. */
    val folderSheet = FolderSheetController(folderRepository, viewModelScope, coroutineDispatcher)

    val form: State<BookmarkFormState> = transform(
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
            // The fields' text is copied into the saved form as it changes.
            launch {
                snapshotFlow { addressField.text.toString() to titleField.text.toString() }
                    .collect { (typedAddress, typedTitle) ->
                        address = typedAddress
                        title = typedTitle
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

    fun onEvent(event: FormEvent) {
        events.trySend(event)
    }

    /** Saves a link shared into the app, in Home, and shows its preview meanwhile. */
    fun saveSharedLink(url: String, onSuccess: () -> Unit = {}) {
        onEvent(FormEvent.AddressChanged(url))
        _uiState.value = _uiState.value.copy(isSaving = true, saveError = null)
        viewModelScope.launch(coroutineDispatcher) {
            try {
                val unfurlResult = unfurler.unfurl(url)
                val extra = unfurlResult?.ogExtra()
                val bookmark = unfurlResult?.toBookmarkMapper(url)?.apply {
                    name = extra?.name
                    mediaType = extra?.mediaType
                    folderId = currentFolder.value.folderId
                } ?: Bookmark(rawUrl = url, url = url, folderId = currentFolder.value.folderId)
                _bookmarkStateFlow.value = bookmark
                bookmarkRepository.saveAndSyncBookmark(bookmark)
                _uiState.value = _uiState.value.copy(isSaving = false, bookmarkSaved = true)
                withContext(Dispatchers.Main) { onSuccess() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("tassel", "Error saving shared link", e)
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    saveError = "Couldn't save bookmark. Try again."
                )
            }
        }
    }

    fun fetchMetadataForUrl(url: String) {
        if (url.isBlank()) return

        viewModelScope.launch(coroutineDispatcher) {
            _uiState.value = _uiState.value.copy(isFetchingMetadata = true, urlError = null)
            val formState = form.value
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
                    _uiState.value = _uiState.value.copy(isFetchingMetadata = false)
                } else {
                    _uiState.value = _uiState.value.copy(
                        isFetchingMetadata = false,
                        urlError = "Couldn't fetch page info"
                    )
                    _bookmarkStateFlow.value = Bookmark(
                        rawUrl = url,
                        url = url,
                        title = formState.title.ifBlank { null },
                        folderId = formState.folderId
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("tassel", "Error fetching metadata", e)
                _uiState.value = _uiState.value.copy(
                    isFetchingMetadata = false,
                    urlError = "Couldn't fetch page info"
                )
                _bookmarkStateFlow.value = Bookmark(
                    rawUrl = url,
                    url = url,
                    title = formState.title.ifBlank { null },
                    folderId = formState.folderId
                )
            }
        }
    }

    fun saveBookmarkForm(onSuccess: () -> Unit = {}) {
        _uiState.value = _uiState.value.copy(isSaving = true, saveError = null)

        val formState = form.value
        val currentFolderId = formState.folderId
        val currentTitle = formState.title.ifBlank { null }
        val currentAddress = formState.address

        if (formState.isEdit) {
            viewModelScope.launch(coroutineDispatcher) {
                try {
                    // After a process death the stored bookmark is read again.
                    val stored = bookmarkStateFlow.value as? Bookmark
                        ?: bookmarkRepository.getBookmarkById(formState.editId)
                    val bookmark = stored.copy(
                        title = currentTitle,
                        folderId = currentFolderId
                    )
                    bookmarkRepository.saveAndSyncBookmark(bookmark)
                    _uiState.value = _uiState.value.copy(isSaving = false, bookmarkSaved = true)
                    withContext(Dispatchers.Main) { onSuccess() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("tassel", "Error saving bookmark", e)
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        saveError = "Couldn't save bookmark. Try again."
                    )
                }
            }
        } else {
            viewModelScope.launch(coroutineDispatcher) {
                try {
                    val currentPreview = _bookmarkStateFlow.value
                    if (currentPreview is Bookmark && currentPreview.rawUrl.isNotBlank()) {
                        val bookmarkToSave = currentPreview.copy(
                            title = currentTitle ?: currentPreview.title,
                            folderId = currentFolderId
                        )
                        Log.d("tassel", "Saving bookmark with folderId: ${bookmarkToSave.folderId}")
                        bookmarkRepository.saveAndSyncBookmark(bookmarkToSave)
                        _uiState.value = _uiState.value.copy(isSaving = false, bookmarkSaved = true)
                        withContext(Dispatchers.Main) { onSuccess() }
                    } else if (currentAddress.isNotBlank()) {
                        val unfurlResult = unfurler.unfurl(currentAddress)
                        val extra = unfurlResult?.ogExtra()
                        if (unfurlResult != null) {
                            bookmarkRepository.saveAndSyncBookmark(
                                unfurlResult.toBookmarkMapper(currentAddress).apply {
                                    folderId = currentFolderId
                                    name = extra?.name
                                    mediaType = extra?.mediaType
                                }
                            )
                        } else {
                            bookmarkRepository.saveAndSyncBookmark(
                                Bookmark(
                                    rawUrl = currentAddress,
                                    url = currentAddress,
                                    title = currentTitle,
                                    folderId = currentFolderId
                                )
                            )
                        }
                        _uiState.value =
                            _uiState.value.copy(isSaving = false, bookmarkSaved = true)
                        withContext(Dispatchers.Main) { onSuccess() }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("tassel", "Error saving bookmark", e)
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        saveError = "Couldn't save bookmark. Try again."
                    )
                }
            }
        }
    }

    fun clearSavedState() {
        _uiState.value = _uiState.value.copy(bookmarkSaved = false)
    }

    fun loadBookmark(id: Long) {
        viewModelScope.launch(coroutineDispatcher) {
            val loaded = bookmarkRepository.getBookmarkById(id)
            val folder = folderRepository.getFolderById(loaded.folderId ?: HOME_FOLDER_ID)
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

    /** The folder a bookmark shared into the app saves in: Home. */
    val currentFolder = MutableStateFlow(FileTree()).asStateFlow()
}

private fun UnfurlResult.toBookmarkMapper(rawUrl: String): Bookmark = Bookmark(
    rawUrl = rawUrl,
    url = this.url.toString(),
    title = this.title,
    desc = this.description,
    favIcon = this.favicon.toString(),
    imageUrl = this.thumbnail.toString()
)

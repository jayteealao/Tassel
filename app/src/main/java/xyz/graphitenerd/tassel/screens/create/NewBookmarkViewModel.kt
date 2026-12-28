package xyz.graphitenerd.tassel.screens.create

import android.util.Log
import androidx.appstate.transform.transform
import androidx.compose.foundation.text.input.TextFieldState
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.share.LinkPreview
import xyz.graphitenerd.tassel.screens.share.PageDetails
import xyz.graphitenerd.tassel.screens.share.filledFrom
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.state.transformContainer

/**
 * Add and Edit Bookmark. [formRoute] says which: a new bookmark in a folder, or a stored one to
 * edit. The form is saved with the screen, so typed fields come back after rotation and after the
 * system closes the app; the route is applied only to a form that was not restored.
 *
 * A save runs in [appScope], so closing the form at once cannot cancel it. A new bookmark is stored
 * at once; when its page has not answered yet, what it says is filled in later, see [PageDetails].
 */
@HiltViewModel(assistedFactory = NewBookmarkViewModel.Factory::class)
class NewBookmarkViewModel @AssistedInject constructor(
    private val bookmarkRepository: IBookmarkRepository,
    private val folderRepository: IFolderRepository,
    private val coroutineDispatcher: CoroutineDispatcher,
    private val details: PageDetails,
    private val appScope: CoroutineScope,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    @Assisted private val formRoute: TasselRoute? = null
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(formRoute: TasselRoute?): NewBookmarkViewModel
    }

    private val _bookmarkStateFlow = MutableStateFlow<Bookmark?>(null)
    val bookmarkStateFlow = _bookmarkStateFlow.asStateFlow()

    private val _uiState = MutableStateFlow(AddBookmarkUiState())
    val uiState = _uiState.asStateFlow()

    /** The page that is or was fetched for the Preview; null once a save took it over. */
    private var fetch: PageFetch? = null

    /** Shows the page of [fetch] once it is in. */
    private var showing: Job? = null

    private class PageFetch(val link: String, val page: Deferred<LinkPreview?>)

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

    /** The saved bookmark that the open folder sheet moves; null while it picks the form's folder. */
    private var movingSaved: SaveError.LinkTaken? = null

    init {
        // "Already saved in" names a folder that is no longer here once the phone was emptied.
        viewModelScope.launch {
            bookmarkRepository.emptied.drop(1).collect {
                _uiState.update { it.copy(saveError = null) }
            }
        }
    }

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
        var pageTitle by rememberSaveable { mutableStateOf("") }
        var pageLink by rememberSaveable { mutableStateOf("") }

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

                    is FormEvent.PageRead -> {
                        val isOfOtherPage = titleField.text.toString() == pageTitle &&
                            pageLink != event.link
                        if (isOfOtherPage) titleField.setTextAndPlaceCursorAtEnd("")
                        if (event.title != null && titleField.text.isBlank()) {
                            pageTitle = event.title
                            pageLink = event.link
                            titleField.setTextAndPlaceCursorAtEnd(event.title)
                        }
                    }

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
                }
            }
        }

        BookmarkFormState(
            address,
            title,
            folderId,
            folderLabel,
            editId,
            loading,
            if (pageTitle.isEmpty()) null else PageTitle(pageLink, pageTitle)
        )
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
     * Preview then shows the plain row. The page of the link before is no longer waited for.
     */
    fun fetchMetadataForUrl(text: String) {
        val link = (checkLink(text) as? LinkCheck.Valid)?.url ?: return
        if (fetch?.link == link) return
        fetch?.page?.cancel()
        showing?.cancel()

        val page = appScope.async(coroutineDispatcher) { details.of(link) }
        fetch = PageFetch(link, page)
        onEvent(FormEvent.PageRead(link, title = null))
        _uiState.update { it.copy(isFetchingMetadata = true) }
        showing = viewModelScope.launch(coroutineDispatcher) {
            val found = page.await()
            val row = newBookmark(form.value, link)
            _bookmarkStateFlow.value = if (found == null) row else row.filledFrom(found)
            found?.title?.takeIf { it.isNotBlank() }?.let { onEvent(FormEvent.PageRead(link, it)) }
            _uiState.update { it.copy(isFetchingMetadata = false) }
        }
    }

    override fun onCleared() {
        fetch?.page?.cancel()
    }

    private fun newBookmark(form: BookmarkFormState, link: String) = Bookmark(
        rawUrl = link,
        url = link,
        title = form.titleFor(link),
        folderId = form.folderId
    )

    /**
     * Saves the form, then calls [onSuccess]. Nothing is saved while the link is blank or not a
     * web link, while the bookmark to edit still loads, or when another bookmark has the link: that
     * one stays as it is, and the form says so. An edit keeps the stored page details and saves the
     * title, the folder and, when it changed, the link.
     */
    fun saveBookmarkForm(onSuccess: () -> Unit = {}) {
        val formState = form.value
        val link = (formState.linkCheck as? LinkCheck.Valid)?.url
        if (!formState.canSave || link == null) return
        _uiState.update { it.copy(isSaving = true, saveError = null) }

        // From here on the page is fetched for the bookmark, also when the form is closed.
        val page = fetch?.takeIf { it.link == link }?.page
        if (page != null) fetch = null
        val saving = appScope.async(coroutineDispatcher) {
            try {
                if (formState.isEdit) saveEdit(formState, link) else saveNew(formState, link, page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The kind alone: the message can hold the link.
                Log.e("Tassel", "A bookmark was not saved: ${e.javaClass.simpleName}")
                SaveError.NotStored
            }
        }
        viewModelScope.launch(coroutineDispatcher) {
            val error = saving.await()
            _uiState.update { it.copy(isSaving = false, saveError = error) }
            if (error == null) withContext(Dispatchers.Main) { onSuccess() }
        }
    }

    /** Stores a new bookmark of [link] at once, with what [page] says when that is in already. */
    private suspend fun saveNew(
        formState: BookmarkFormState,
        link: String,
        page: Deferred<LinkPreview?>?
    ): SaveError? {
        val isPageIn = page?.isCompleted == true
        val found = if (isPageIn) page.await() else null
        val typed = newBookmark(formState, link)
        val new = if (found == null) typed else typed.filledFrom(found)
        val taken = bookmarkRepository.saveIfFree(new, isNew = true)
        // One that was saved before without its page, as that failed then, gets another try.
        val lacksPage = if (taken == null) !isPageIn else taken.title.isNullOrBlank()
        if (lacksPage) fillInLater(taken ?: new, page) else bookmarkRepository.sendToCloud()
        return taken?.let { refusal(it) }
    }

    /**
     * Fills in [saved] once its [page] is in, then sends it. When the app is closed before that, the
     * bookmark keeps its link and is sent at the next start.
     */
    private fun fillInLater(saved: Bookmark, page: Deferred<LinkPreview?>?) {
        appScope.launch(coroutineDispatcher) {
            try {
                val found = if (page == null) details.of(saved.rawUrl) else page.await()
                if (found != null) details.fillIn(saved, found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Tassel", "A preview was not stored: ${e.javaClass.simpleName}")
            }
            bookmarkRepository.sendToCloud()
        }
    }

    private suspend fun saveEdit(formState: BookmarkFormState, link: String): SaveError? {
        // A sync can have brought a newer version since the form was filled in: only what the person
        // changed goes into it. After a process death that is the whole form.
        val shown = bookmarkStateFlow.value
        val title = formState.title.ifBlank { null }
        val taken = bookmarkRepository.edit(formState.editId, shown) { stored ->
            val before = shown ?: stored
            val linkChanged = formState.address.trim() != before.rawUrl
            val titleChanged = title != before.title?.ifBlank { null }
            val folderChanged = formState.folderId != (before.folderId ?: HOME_FOLDER_ID)
            stored.copy(
                rawUrl = if (linkChanged) link else stored.rawUrl,
                url = if (linkChanged) link else stored.url,
                title = if (titleChanged) title else stored.title,
                folderId = if (folderChanged) formState.folderId else stored.folderId
            )
        }
        if (taken != null) return refusal(taken)
        bookmarkRepository.sendToCloud()
        return null
    }

    /**
     * The bookmark [saved] has the link already. A bookmark is stored under its link, so a save would
     * write over that one: the form says where it is instead.
     */
    private suspend fun refusal(saved: Bookmark): SaveError {
        val folder = folderOrHome(saved.folderId ?: HOME_FOLDER_ID)
        return SaveError.LinkTaken(saved, folder.label)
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
                _uiState.value = _uiState.value.copy(saveError = SaveError.Gone)
                return@launch
            }
            val folder = folderOrHome(loaded.folderId ?: HOME_FOLDER_ID)
            _bookmarkStateFlow.value = loaded
            onEvent(
                FormEvent.Loaded(
                    editId = id,
                    address = loaded.rawUrl,
                    title = loaded.title.orEmpty(),
                    folderId = folder.folderId,
                    folderLabel = folder.label
                )
            )
        }
    }

    /** Starts a new bookmark saved in [folderId]; a folder that no longer exists means Home. */
    fun startNew(folderId: Long) {
        viewModelScope.launch {
            onEvent(withContext(coroutineDispatcher) { folderOrHome(folderId) })
        }
    }

    /** The folder [id] with the name to show; a folder that no longer exists means Home. */
    private suspend fun folderOrHome(id: Long): FormEvent.FolderChosen = try {
        val folder = folderRepository.getFolderById(id)
        FormEvent.FolderChosen(folder.id, FolderSheetCopy.displayName(folder.id, folder.name))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FormEvent.FolderChosen(HOME_FOLDER_ID, FolderSheetCopy.HOME)
    }

    /** Opens the folder sheet to choose where the bookmark is saved. */
    fun openChooseSheet() {
        movingSaved = null
        folderSheet.open(
            FolderSheetMode.Choose(nowLabel = form.value.folderLabel),
            form.value.folderId
        )
    }

    /** Opens the folder sheet to move the bookmark that has the link already, as a share can. */
    fun openMoveSavedSheet() {
        val taken = _uiState.value.saveError as? SaveError.LinkTaken ?: return
        movingSaved = taken
        folderSheet.open(
            FolderSheetMode.Choose(nowLabel = taken.folderLabel),
            taken.saved.folderId ?: HOME_FOLDER_ID
        )
    }

    /** Takes the folder the sheet confirms, for the form or the saved bookmark, and closes the sheet. */
    fun confirmChoose() {
        val target = folderSheet.confirmTarget() ?: return
        folderSheet.dismiss()
        val taken = movingSaved
        if (taken == null) {
            onEvent(FormEvent.FolderChosen(target.id, target.label))
        } else {
            moveSaved(taken, target)
        }
    }

    /** Moves the bookmark of [taken] to [target]; when that fails, the message says so. */
    private fun moveSaved(taken: SaveError.LinkTaken, target: FolderCrumb) {
        viewModelScope.launch(coroutineDispatcher) {
            val outcome = try {
                val ids = listOf(taken.saved.id)
                // None moves either when it is in that folder already.
                val moved = bookmarkRepository.moveBookmarks(ids, target.id)
                if (moved == 0 && bookmarkRepository.getBookmarksById(ids).isEmpty()) {
                    SaveError.Gone
                } else {
                    SaveError.LinkTaken(taken.saved.copy(folderId = target.id), target.label)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The kind alone: the message can hold a link.
                Log.w("Tassel", "A move of a saved link failed: ${e.javaClass.simpleName}")
                taken.copy(moveFailed = true)
            }
            _uiState.value = _uiState.value.copy(saveError = outcome)
        }
    }
}

private const val CLIPBOARD_LINK_KEY = "clipboardLink"

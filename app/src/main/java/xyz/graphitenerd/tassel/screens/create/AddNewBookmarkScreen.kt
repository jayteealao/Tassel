package xyz.graphitenerd.tassel.screens.create

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.share.ShareCopy
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.FormTopBar
import xyz.graphitenerd.tassel.ui.components.Notice
import xyz.graphitenerd.tassel.ui.components.NoticeTone
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** How long the Link field must stay unchanged before its page is fetched for the Preview. */
private const val PREVIEW_DEBOUNCE_MS = 800L

/**
 * Add and Edit bookmark. Add offers "Paste link" when it opens empty and a web link is on the
 * clipboard, and shows a Preview of the row the bookmark will be; Edit opens with the stored
 * bookmark. Both save from the foot and close with Close or Back.
 */
@Composable
fun AddBookmarkScreen(addNewVM: NewBookmarkViewModel, onBack: () -> Unit = {}) {
    val form by addNewVM.form
    val fetched by addNewVM.bookmarkStateFlow.collectAsStateWithLifecycle()
    val ui by addNewVM.uiState.collectAsStateWithLifecycle()
    val folderSheetState by addNewVM.folderSheet.state.collectAsStateWithLifecycle()
    val isEdit = form.isEdit || addNewVM.opensForEdit
    val clipboard = LocalClipboard.current
    val clipboardLink by addNewVM.clipboardLink.collectAsStateWithLifecycle()

    // The clipboard is read once, when Add opens empty; only a web link is offered.
    LaunchedEffect(Unit) {
        if (isEdit || form.address.isNotBlank()) return@LaunchedEffect
        val text = try {
            clipboard.getClipEntry()?.clipData
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.text?.toString()?.trim()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        addNewVM.offerClipboardText(text)
    }

    val address = form.address
    LaunchedEffect(address) {
        if (isEdit || checkLink(address) !is LinkCheck.Valid) return@LaunchedEffect
        delay(PREVIEW_DEBOUNCE_MS)
        addNewVM.fetchMetadataForUrl(address)
    }

    FolderBottomSheet(
        state = folderSheetState,
        events = addNewVM.folderSheet.events,
        onConfirm = addNewVM::confirmChoose
    )
    BookmarkFormContent(
        form = form,
        addressField = addNewVM.addressField,
        titleField = addNewVM.titleField,
        ui = ui,
        preview = previewOf(form, fetched, ui.isFetchingMetadata),
        clipboardLink = clipboardLink,
        onPaste = { clipboardLink?.let { addNewVM.onEvent(FormEvent.AddressChanged(it)) } },
        onFolderClick = addNewVM::openChooseSheet,
        onSave = { addNewVM.saveBookmarkForm(onSuccess = onBack) },
        onClose = onBack,
        isEdit = isEdit,
        onMoveSaved = addNewVM::openMoveSavedSheet
    )
}

/** What the Preview shows for the form's link and the page fetched for it, if any. */
internal fun previewOf(form: BookmarkFormState, fetched: Bookmark?, fetching: Boolean): PreviewUi =
    when (val link = form.linkCheck) {
        LinkCheck.Empty -> PreviewUi.Empty
        LinkCheck.Invalid -> PreviewUi.Invalid
        is LinkCheck.Valid -> when {
            fetching -> PreviewUi.Loading
            fetched != null && fetched.rawUrl == link.url ->
                PreviewUi.Row(fetched.copy(title = form.title.ifBlank { fetched.title }))
            else -> PreviewUi.Row(
                Bookmark(rawUrl = link.url, url = link.url, title = form.title.ifBlank { null })
            )
        }
    }

/**
 * The form of Add and Edit bookmark as plain state and callbacks: the form top bar, a notice when
 * it was not saved, "Paste link" on an empty Add with [clipboardLink], the Link and Title fields, the
 * "Save in" field, the Preview on Add, and the Save button at the foot.
 */
@Composable
fun BookmarkFormContent(
    form: BookmarkFormState,
    addressField: TextFieldState,
    titleField: TextFieldState,
    ui: AddBookmarkUiState,
    preview: PreviewUi,
    clipboardLink: String?,
    onPaste: () -> Unit,
    onFolderClick: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    isEdit: Boolean = form.isEdit,
    onMoveSaved: () -> Unit = {}
) {
    val colors = tasselColors()
    val gutter = Modifier.padding(horizontal = DesignTokens.Space.gutter)
    // A new, empty bookmark opens with the keyboard on the link, the one field it needs. It
    // happens once, so coming back to the screen does not take the focus again.
    val linkFocus = remember { FocusRequester() }
    var linkFocused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (linkFocused || isEdit || form.address.isNotBlank()) return@LaunchedEffect
        linkFocused = true
        linkFocus.requestFocus()
    }
    Scaffold(
        modifier = modifier,
        containerColor = colors.ground,
        // The app frame keeps the content clear of the system bars and the keyboard already.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            FormTopBar(title = if (isEdit) "Edit bookmark" else "New bookmark", onClose = onClose)
        },
        bottomBar = {
            FormFoot(
                label = if (isEdit) "Save changes" else "Save bookmark",
                enabled = form.canSave && !ui.isSaving,
                onClick = onSave
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // That a link is taken is said about that link only: with another one it goes.
            val link = (form.linkCheck as? LinkCheck.Valid)?.url
            val error = ui.saveError
            if (error != null && (error !is SaveError.LinkTaken || error.saved.rawUrl == link)) {
                NotSavedNotice(error, isEdit, onTryAgain = onSave, onMoveSaved = onMoveSaved)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = DesignTokens.Space.space5),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space5)
            ) {
                if (!isEdit && clipboardLink != null && form.address.isBlank()) {
                    PasteLinkRow(link = clipboardLink, onPaste = onPaste)
                }
                FormTextField(
                    state = addressField,
                    label = "Link",
                    icon = Icons.Filled.Link,
                    placeholder = "https://",
                    error = form.linkError,
                    enabled = !form.loading,
                    modifier = gutter,
                    focusRequester = linkFocus,
                    // A link is typed, not written: the URL keyboard, and no autocorrect to undo.
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next
                    )
                )
                FormTextField(
                    state = titleField,
                    label = if (isEdit) "Title" else "Title (optional)",
                    icon = Icons.Filled.Edit,
                    multiLine = true,
                    placeholder = when {
                        ui.isFetchingMetadata -> "Getting the page title…"
                        isEdit -> "Untitled: add a title"
                        else -> "We’ll fill this in from the page"
                    },
                    enabled = !form.loading && !ui.isFetchingMetadata,
                    modifier = gutter
                )
                FolderSelectorRow(
                    label = form.folderLabel,
                    onClick = onFolderClick,
                    enabled = !form.loading,
                    modifier = gutter
                )
            }
            if (!isEdit) {
                PreviewSection(preview, modifier = gutter)
            }
        }
    }
}

/**
 * Why the form was not saved. A new bookmark whose link is saved already is no error: the notice
 * says where that bookmark is and, like the share sheet, offers to change its folder.
 */
@Composable
private fun NotSavedNotice(
    error: SaveError,
    isEdit: Boolean,
    onTryAgain: () -> Unit,
    onMoveSaved: () -> Unit
) {
    val modifier = Modifier.padding(top = DesignTokens.Space.space4)
    if (error is SaveError.LinkTaken && !isEdit) {
        Notice(
            title = if (error.moveFailed) {
                FolderSheetCopy.moveFailedTitle(FolderSheetCopy.items(1, 0))
            } else {
                "Already saved in ${error.folderLabel}"
            },
            body = if (error.moveFailed) {
                FolderSheetCopy.MOVE_FAILED_BODY
            } else {
                "Nothing new was saved."
            },
            tone = if (error.moveFailed) NoticeTone.Error else NoticeTone.Info,
            actionLabel = ShareCopy.CHANGE_FOLDER,
            onAction = onMoveSaved,
            modifier = modifier
        )
        return
    }
    val canTryAgain = error == SaveError.NotStored
    Notice(
        title = if (isEdit) "Changes not saved" else "Bookmark not saved",
        body = when (error) {
            SaveError.NotStored -> "Tassel couldn’t write to this phone’s storage. Try again."

            SaveError.Gone -> "This bookmark is no longer saved. Go back to your bookmarks."

            is SaveError.LinkTaken ->
                "This link is already saved as another bookmark, in ${error.folderLabel}."
        },
        tone = NoticeTone.Error,
        actionLabel = if (canTryAgain) "Try again" else null,
        onAction = if (canTryAgain) onTryAgain else null,
        modifier = modifier
    )
}

@Composable
private fun NotSavedPreview(error: SaveError, isEdit: Boolean, dark: Boolean = false) =
    TasselTheme(darkTheme = dark) {
        Box(Modifier.background(tasselColors().ground)) { NotSavedNotice(error, isEdit, {}, {}) }
    }

@Preview
@Composable
private fun MoveFailedPreview() =
    NotSavedPreview(takenForPreview.copy(moveFailed = true), isEdit = false)

private val takenForPreview =
    SaveError.LinkTaken(Bookmark(rawUrl = "https://ardia.dev/"), "Reading for the long winter")

@Preview
@Composable
private fun AlreadySavedPreview() = NotSavedPreview(takenForPreview, isEdit = false)

@Preview
@Composable
private fun AlreadySavedDarkPreview() = NotSavedPreview(takenForPreview, isEdit = false, dark = true)

@Preview(fontScale = 2f)
@Composable
private fun AlreadySavedLargeTextPreview() = NotSavedPreview(takenForPreview, isEdit = false)

@Preview
@Composable
private fun LinkTakenByAnotherPreview() = NotSavedPreview(takenForPreview, isEdit = true)

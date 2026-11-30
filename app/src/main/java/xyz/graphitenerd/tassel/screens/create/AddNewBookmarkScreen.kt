package xyz.graphitenerd.tassel.screens.create

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Scaffold
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.EmptyBookmark
import xyz.graphitenerd.tassel.ui.FileTree
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.components.tasselColors

@Composable
fun AddBookmarkScreen(addNewVM: NewBookmarkViewModel, onBack: () -> Unit = {}) {
    val formState by addNewVM.form
    val previewBookmark by addNewVM.bookmarkStateFlow.collectAsState()
    val uiState by addNewVM.uiState.collectAsState()
    val folderSheetState by addNewVM.folderSheet.state.collectAsStateWithLifecycle()

    val isEditMode = formState.isEdit

    val url = formState.address
    LaunchedEffect(url) {
        if (url.isBlank() || url.length < 8) return@LaunchedEffect
        delay(800)
        addNewVM.fetchMetadataForUrl(url)
    }

    FolderBottomSheet(
        state = folderSheetState,
        events = addNewVM.folderSheet.events,
        onConfirm = addNewVM::confirmChoose
    )
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditMode) "Edit Bookmark" else "New Bookmark",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = tasselColors().text
                        )
                    }
                },
                backgroundColor = tasselColors().surface,
                contentColor = tasselColors().text,
                elevation = 0.dp
            )
        },
        bottomBar = {
            FormFoot(
                label = "Save bookmark",
                enabled = formState.canSave && !uiState.isSaving,
                onClick = { addNewVM.saveBookmarkForm(onSuccess = onBack) }
            )
        },
        backgroundColor = tasselColors().ground
    ) { innerPadding ->
        AddBookmarkContent(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            addressField = addNewVM.addressField,
            titleField = addNewVM.titleField,
            folderLabel = formState.folderLabel,
            previewBookmark = if (previewBookmark == EmptyBookmark) {
                null
            } else {
                previewBookmark as Bookmark
            },
            isFetchingMetadata = uiState.isFetchingMetadata,
            linkError = formState.linkError,
            onFolderClick = addNewVM::openChooseSheet
        )
    }
}

@Composable
private fun AddBookmarkContent(
    modifier: Modifier = Modifier,
    addressField: TextFieldState,
    titleField: TextFieldState,
    folderLabel: String,
    previewBookmark: Bookmark?,
    isFetchingMetadata: Boolean,
    linkError: String?,
    onFolderClick: () -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .background(tasselColors().ground)
            .padding(horizontal = 20.dp)
            .verticalScroll(scrollState)
    ) {
        Divider(color = tasselColors().hairline)
        Spacer(Modifier.height(16.dp))

        FormTextField(addressField, "Link", Icons.Filled.Link, error = linkError)

        Spacer(Modifier.height(16.dp))

        FormTextField(titleField, "Title (optional)", Icons.Filled.Edit, multiLine = true)

        Spacer(Modifier.height(16.dp))

        FolderSelectorRow(label = folderLabel, onClick = onFolderClick)

        Spacer(Modifier.height(20.dp))
        Divider(color = tasselColors().hairline)
        Spacer(Modifier.height(12.dp))

        PreviewSection(
            when {
                isFetchingMetadata -> PreviewUi.Loading
                previewBookmark != null -> PreviewUi.Row(previewBookmark)
                else -> PreviewUi.Empty
            }
        )

        Spacer(Modifier.height(80.dp))
    }
}

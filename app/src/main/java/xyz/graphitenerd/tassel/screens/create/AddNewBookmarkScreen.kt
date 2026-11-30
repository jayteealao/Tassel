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
            PrimaryActionBar(
                isSaving = uiState.isSaving,
                isEnabled = formState.address.isNotBlank(),
                saveError = uiState.saveError,
                onClick = { addNewVM.saveBookmarkForm(onSuccess = onBack) }
            )
        },
        backgroundColor = tasselColors().ground
    ) { innerPadding ->
        AddBookmarkContent(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            urlValue = formState.address,
            titleValue = formState.title,
            selectedFolder = FileTree(formState.folderLabel, formState.folderId),
            previewBookmark = if (previewBookmark == EmptyBookmark) {
                null
            } else {
                previewBookmark as Bookmark
            },
            isFetchingMetadata = uiState.isFetchingMetadata,
            linkError = formState.linkError,
            onUrlChange = { addNewVM.onEvent(FormEvent.AddressChanged(it)) },
            onTitleChange = { addNewVM.onEvent(FormEvent.TitleChanged(it)) },
            onFolderClick = addNewVM::openChooseSheet
        )
    }
}

@Composable
private fun AddBookmarkContent(
    modifier: Modifier = Modifier,
    urlValue: String,
    titleValue: String,
    selectedFolder: FileTree?,
    previewBookmark: Bookmark?,
    isFetchingMetadata: Boolean,
    linkError: String?,
    onUrlChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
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

        UrlFieldSection(
            value = urlValue,
            isLoading = isFetchingMetadata,
            error = linkError,
            onValueChange = onUrlChange
        )

        Spacer(Modifier.height(16.dp))

        TitleFieldSection(
            value = titleValue,
            onValueChange = onTitleChange
        )

        Spacer(Modifier.height(16.dp))

        FolderSelectorRow(
            selectedFolder = selectedFolder,
            onClick = onFolderClick
        )

        Spacer(Modifier.height(20.dp))
        Divider(color = tasselColors().hairline)
        Spacer(Modifier.height(12.dp))

        PreviewSection(
            isLoading = isFetchingMetadata,
            bookmark = previewBookmark
        )

        Spacer(Modifier.height(80.dp))
    }
}

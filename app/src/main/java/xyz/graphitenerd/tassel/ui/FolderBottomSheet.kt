package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.ui.components.Breadcrumb
import xyz.graphitenerd.tassel.ui.components.ButtonTone
import xyz.graphitenerd.tassel.ui.components.Notice
import xyz.graphitenerd.tassel.ui.components.NoticeTone
import xyz.graphitenerd.tassel.ui.components.TasselButton
import xyz.graphitenerd.tassel.ui.components.TasselListItem
import xyz.graphitenerd.tassel.ui.foldersheet.CreateForm
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetEvents
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState
import xyz.graphitenerd.tassel.ui.foldersheet.SheetError
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselColors
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * The folder sheet: one modal sheet that moves bookmarks, chooses where a bookmark is saved, and
 * creates folders. [state] says which job and what to show; the callbacks report what the person
 * did. It shows while [FolderSheetUiState.visible] is true and slides away when it turns false.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderBottomSheet(
    state: FolderSheetUiState,
    onDismiss: () -> Unit,
    onBrowse: (Long) -> Unit,
    onPick: (Long) -> Unit,
    onStartCreate: () -> Unit,
    onNameChange: (String) -> Unit,
    onSubmitCreate: () -> Unit,
    onCancelCreate: () -> Unit,
    onConfirm: () -> Unit,
    onRetry: () -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(state.visible) }
    LaunchedEffect(state.visible) {
        if (state.visible) {
            open = true
        } else if (open) {
            sheetState.hide()
            open = false
        }
    }
    if (!open && !state.visible) return

    val colors = tasselColors()
    val close: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(
            topStart = DesignTokens.Radius.radiusLg,
            topEnd = DesignTokens.Radius.radiusLg
        ),
        containerColor = colors.surfaceRaised,
        contentColor = colors.text,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                width = DesignTokens.Size.sizeControl,
                height = DesignTokens.Space.space1,
                color = colors.border
            )
        }
    ) {
        FolderSheetContent(
            state = state,
            colors = colors,
            onClose = close,
            onBrowse = onBrowse,
            onPick = onPick,
            onStartCreate = onStartCreate,
            onNameChange = onNameChange,
            onSubmitCreate = onSubmitCreate,
            onCancelCreate = onCancelCreate,
            onConfirm = onConfirm,
            onRetry = onRetry
        )
    }
}

/** The folder sheet with its events in one [events] bundle; [onConfirm] and [onRetry] are the screen's. */
@Composable
fun FolderBottomSheet(
    state: FolderSheetUiState,
    events: FolderSheetEvents,
    onConfirm: () -> Unit,
    onRetry: () -> Unit = onConfirm
) {
    FolderBottomSheet(
        state = state,
        onDismiss = events.onDismiss,
        onBrowse = events.onBrowse,
        onPick = events.onPick,
        onStartCreate = events.onStartCreate,
        onNameChange = events.onNameChange,
        onSubmitCreate = events.onSubmitCreate,
        onCancelCreate = events.onCancelCreate,
        onConfirm = onConfirm,
        onRetry = onRetry
    )
}

/** The inside of the folder sheet, without the sheet itself, so tests and previews can draw it. */
@Composable
fun FolderSheetContent(
    state: FolderSheetUiState,
    onClose: () -> Unit,
    onBrowse: (Long) -> Unit,
    onPick: (Long) -> Unit,
    onStartCreate: () -> Unit,
    onNameChange: (String) -> Unit,
    onSubmitCreate: () -> Unit,
    onCancelCreate: () -> Unit,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    colors: TasselColors = tasselColors()
) {
    val title = FolderSheetCopy.title(state.mode)
    val create = state.create
    Column(modifier.fillMaxWidth().semantics { paneTitle = title }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = DesignTokens.Space.space1, end = DesignTokens.Space.space4),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.focusOutline().size(DesignTokens.Size.sizeTarget)
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = FolderSheetCopy.CLOSE,
                    tint = colors.text
                )
            }
            Text(
                text = title,
                color = colors.text,
                fontSize = DesignTokens.Type.textLg,
                lineHeight = DesignTokens.Type.textLg * 1.25f,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
        }
        Text(
            text = FolderSheetCopy.subtitle(state.mode, state.path),
            color = colors.textSecondary,
            fontSize = DesignTokens.Type.textSm,
            modifier = Modifier.padding(
                start = DesignTokens.Space.gutter,
                end = DesignTokens.Space.gutter,
                bottom = DesignTokens.Space.space2
            )
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
            if (create == null) {
                BrowseBody(state, colors, onBrowse, onPick, onStartCreate, onRetry)
            } else {
                NameField(create, colors, onNameChange, onSubmitCreate)
            }
        }

        Box(
            Modifier.fillMaxWidth().height(
                DesignTokens.Radius.hairlineWidth
            ).background(colors.hairline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = DesignTokens.Space.space4,
                    end = DesignTokens.Space.space4,
                    top = DesignTokens.Space.space3,
                    bottom = DesignTokens.Space.space4
                ),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (create == null) {
                TasselButton(
                    text = FolderSheetCopy.NEW_FOLDER,
                    onClick = onStartCreate,
                    tone = ButtonTone.Outlined,
                    icon = Icons.Outlined.CreateNewFolder,
                    enabled = !state.loading
                )
                TasselButton(
                    text = FolderSheetCopy.confirmLabel(state),
                    onClick = onConfirm,
                    enabled = state.confirmTarget != null,
                    modifier = Modifier.weight(1f)
                )
            } else {
                TasselButton(
                    text = FolderSheetCopy.CANCEL,
                    onClick = onCancelCreate,
                    tone = ButtonTone.Text
                )
                TasselButton(
                    text = FolderSheetCopy.confirmLabel(state),
                    onClick = onSubmitCreate,
                    enabled = !create.saving && create.name.isNotBlank(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BrowseBody(
    state: FolderSheetUiState,
    colors: TasselColors,
    onBrowse: (Long) -> Unit,
    onPick: (Long) -> Unit,
    onStartCreate: () -> Unit,
    onRetry: () -> Unit
) {
    // The folder on show is a target too, so Home (or any level with subfolders) can be picked.
    Breadcrumb(
        crumbs = state.path,
        onCrumb = onBrowse,
        onPickCurrent = { onPick(state.here.id) },
        currentPicked = state.pickedId == state.here.id
    )
    when (state.error) {
        SheetError.MoveFailed -> Notice(
            title = FolderSheetCopy.moveFailedTitle(
                (state.mode as? FolderSheetMode.Move)?.what ?: FolderSheetCopy.items(0, 0)
            ),
            body = FolderSheetCopy.MOVE_FAILED_BODY,
            tone = NoticeTone.Error,
            actionLabel = FolderSheetCopy.TRY_AGAIN,
            onAction = onRetry,
            modifier = Modifier.padding(vertical = DesignTokens.Space.space2)
        )

        SheetError.LoadFailed -> Notice(
            title = FolderSheetCopy.LOAD_FAILED_TITLE,
            body = FolderSheetCopy.loadFailedBody(state),
            tone = NoticeTone.Error,
            actionLabel = FolderSheetCopy.TRY_AGAIN,
            onAction = { onBrowse(state.folderId) },
            modifier = Modifier.padding(vertical = DesignTokens.Space.space2)
        )

        null -> Unit
    }
    when {
        state.loading || state.error == SheetError.LoadFailed -> Unit

        state.rows.isEmpty() -> {
            Column(
                modifier = Modifier.padding(
                    horizontal = DesignTokens.Space.gutter,
                    vertical = DesignTokens.Space.space4
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)
            ) {
                Text(
                    text = FolderSheetCopy.emptyTitle(state),
                    color = colors.text,
                    fontSize = DesignTokens.Type.textMd,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = FolderSheetCopy.emptyBody(state),
                    color = colors.textSecondary,
                    fontSize = DesignTokens.Type.textSm
                )
            }
            TasselListItem(
                headline = FolderSheetCopy.NEW_FOLDER_HERE,
                supporting = FolderSheetCopy.createIn(state.path),
                leadingIcon = Icons.Outlined.CreateNewFolder,
                onClick = onStartCreate,
                ground = colors.surfaceRaised
            )
        }

        else -> Column(Modifier.selectableGroup()) {
            state.rows.forEach { row ->
                FolderSheetRow(
                    row = row,
                    selected = row.id == state.pickedId,
                    onSelect = { onPick(row.id) },
                    onOpen = { onBrowse(row.id) }
                )
            }
        }
    }
}

@Composable
private fun NameField(
    form: CreateForm,
    colors: TasselColors,
    onNameChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val field = rememberTextFieldState(form.name)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { onNameChange(it) } }
    var focused by remember { mutableStateOf(false) }
    val edge = when {
        form.error != null -> colors.error
        form.saving -> colors.hairline
        focused -> colors.focus
        else -> colors.border
    }
    // Focus doubles the edge, so a name that shows an error still shows where focus is.
    val edgeWidth = DesignTokens.Radius.borderWidth * (if (focused && !form.saving) 2 else 1)
    Column(
        modifier = Modifier.padding(
            horizontal = DesignTokens.Space.gutter,
            vertical = DesignTokens.Space.space3
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)
    ) {
        BasicTextField(
            state = field,
            enabled = !form.saving,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(
                color = if (form.saving) colors.textSecondary else colors.text,
                fontSize = DesignTokens.Type.textMd
            ),
            cursorBrush = SolidColor(colors.text),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            onKeyboardAction = { onSubmit() },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .semantics { form.error?.let { error(it) } }
                .onFocusChanged { focused = it.isFocused },
            // The label is drawn inside the decorator, so a screen reader reads it as the field's
            // name together with the name typed in it.
            decorator = { inner ->
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)) {
                Text(
                    text = FolderSheetCopy.NAME,
                    color = colors.text,
                    fontSize = DesignTokens.Type.textSm,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DesignTokens.Size.sizeControl)
                        .border(
                            edgeWidth,
                            edge,
                            RoundedCornerShape(DesignTokens.Radius.radiusSm)
                        )
                        .background(
                            if (form.saving) colors.surfaceSunken else colors.surface,
                            RoundedCornerShape(DesignTokens.Radius.radiusSm)
                        )
                        .padding(horizontal = DesignTokens.Space.space3),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                    )
                    Box(Modifier.weight(1f)) { inner() }
                }
                }
            }
        )
        if (form.error != null) {
            Text(text = form.error, color = colors.error, fontSize = DesignTokens.Type.textSm)
        }
    }
}

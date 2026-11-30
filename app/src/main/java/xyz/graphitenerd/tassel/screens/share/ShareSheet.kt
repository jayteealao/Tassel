package xyz.graphitenerd.tassel.screens.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import xyz.graphitenerd.tassel.ui.FolderBottomSheet
import xyz.graphitenerd.tassel.ui.components.ButtonTone
import xyz.graphitenerd.tassel.ui.components.SkeletonRow
import xyz.graphitenerd.tassel.ui.components.StatusIcons
import xyz.graphitenerd.tassel.ui.components.TasselButton
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.ElevationTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** How long a settled share card waits for a touch before it closes, before the system's "Time to take action". */
const val SHARE_IDLE_CLOSE_MS = 6_000L

/**
 * The share sheet of [vm]: the card, the folder sheet that Change folder opens, and the idle
 * close. [onClosed] runs once the card is done: closed, undone, or idle for [idleCloseMillis].
 */
@Composable
fun ShareSheet(vm: ShareViewModel, idleCloseMillis: Long, onClosed: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sheet by vm.folderSheet.state.collectAsStateWithLifecycle()
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(state.closed) {
        if (state.closed) closed()
    }
    ShareSheetHost(
        state = state,
        sheetVisible = sheet.visible,
        idleCloseMillis = idleCloseMillis,
        onIdle = vm::close,
        onChangeFolder = vm::changeFolder,
        onUndo = vm::undo,
        onClose = vm::close,
        onRetry = vm::retry
    )
    if (sheet.visible) {
        FolderBottomSheet(
            state = sheet,
            events = vm.folderSheet.events,
            onConfirm = vm::confirmFolder,
            onRetry = vm.folderSheet::retryLoad
        )
    }
}

/**
 * The card with its idle close: once the card has settled, [onIdle] runs after [idleCloseMillis]
 * with no touch. Any touch starts the pause again, and an open folder sheet holds it.
 */
@Composable
fun ShareSheetHost(
    state: ShareUiState,
    sheetVisible: Boolean,
    idleCloseMillis: Long,
    onIdle: () -> Unit,
    onChangeFolder: () -> Unit,
    onUndo: () -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var touches by remember { mutableIntStateOf(0) }
    val idle by rememberUpdatedState(onIdle)
    val settled = state.settled
    LaunchedEffect(settled, sheetVisible, touches) {
        if (settled && !sheetVisible) {
            delay(idleCloseMillis)
            idle()
        }
    }
    ShareSheetContent(
        state = state,
        onChangeFolder = onChangeFolder,
        onUndo = onUndo,
        onClose = onClose,
        onRetry = onRetry,
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    // Seen before the card or the scrim handles it, and never consumed here.
                    awaitPointerEvent(PointerEventPass.Initial)
                    touches++
                }
            }
        }
    )
}

/**
 * The share sheet over the app the link came from: the scrim, and the share card at its foot
 * inside the gutter. A tap on the scrim closes it; a tap on the card does not. Nothing on it
 * moves: each state is drawn in one frame, so "Remove animations" has nothing to stop.
 */
@Composable
fun ShareSheetContent(
    state: ShareUiState,
    onChangeFolder: () -> Unit,
    onUndo: () -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    val scrimTaps = remember { MutableInteractionSource() }
    Box(modifier.fillMaxSize()) {
        // The scrim sits behind the card, not around it: a clickable parent would merge the
        // card's pane, status and buttons into one spoken node.
        Box(
            Modifier
                .matchParentSize()
                .background(colors.scrim)
                // A tap outside closes the card; the keyboard reaches Close on the card instead.
                .focusProperties { canFocus = false }
                .clickable(
                    interactionSource = scrimTaps,
                    indication = null,
                    onClickLabel = ShareCopy.CLOSE,
                    onClick = onClose
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            verticalArrangement = Arrangement.Bottom
        ) {
            // Bounded by the window, so a card taller than the screen (font scale 2) scrolls.
            Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (state.phase != SharePhase.Starting) {
                    ShareCard(
                        state = state,
                        onChangeFolder = onChangeFolder,
                        onUndo = onUndo,
                        onClose = onClose,
                        onRetry = onRetry,
                        modifier = Modifier.padding(
                            top = DesignTokens.Space.space2,
                            start = DesignTokens.Space.gutter,
                            end = DesignTokens.Space.gutter,
                            bottom = DesignTokens.Space.space4
                        )
                    )
                }
            }
        }
    }
}

/** The confirmation of a share: its status, what was saved, and what can be done about it. */
@Composable
private fun ShareCard(
    state: ShareUiState,
    onChangeFolder: () -> Unit,
    onUndo: () -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    val radius = DesignTokens.Radius.radiusMd
    val shape = RoundedCornerShape(radius)
    val shadow = colors.shadow
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { paneTitle = ShareCopy.SHARE_DIALOG }
            .drawBehind {
                val offset = ElevationTokens.shadowRaisedOffset.toPx()
                drawRoundRect(
                    color = shadow,
                    topLeft = Offset(offset, offset),
                    size = size,
                    cornerRadius = CornerRadius(radius.toPx())
                )
            }
            .clip(shape)
            .background(colors.surfaceRaised)
            .border(DesignTokens.Radius.borderWidth, colors.border, shape)
            // A tap on the card stays on the card: only the scrim around it closes the sheet.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(DesignTokens.Space.space4),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3)
    ) {
        val saved = state.phase == SharePhase.Saved
        StatusLine(
            text = if (saved) ShareCopy.savedTo(state.folderLabel) else ShareCopy.NOT_SAVED,
            failed = !saved
        )
        when (state.phase) {
            SharePhase.Saved -> {
                when (state.preview) {
                    PreviewPhase.Loading -> {
                        Box(Modifier.semantics { contentDescription = ShareCopy.LOADING_PREVIEW }) {
                            SkeletonRow()
                        }
                        LinkLine(state.link)
                    }

                    PreviewPhase.Ready -> {
                        TitleLine(state.title.orEmpty())
                        LinkLine(state.host)
                    }

                    PreviewPhase.Unavailable -> {
                        TitleLine(ShareCopy.PREVIEW_UNAVAILABLE)
                        LinkLine(state.link)
                    }
                }
                Actions {
                    TasselButton(
                        text = ShareCopy.CHANGE_FOLDER,
                        onClick = onChangeFolder,
                        tone = ButtonTone.Outlined,
                        icon = StatusIcons.Folder
                    )
                    TasselButton(text = ShareCopy.UNDO, onClick = onUndo, tone = ButtonTone.Text)
                }
            }

            SharePhase.NoLink -> {
                TitleLine(ShareCopy.NO_LINK)
                LinkLine(ShareCopy.sharedText(state.sharedText))
                Actions {
                    TasselButton(text = ShareCopy.CLOSE, onClick = onClose, tone = ButtonTone.Outlined)
                }
            }

            SharePhase.SaveFailed -> {
                TitleLine(ShareCopy.SAVE_FAILED)
                LinkLine(state.link)
                Actions {
                    TasselButton(
                        text = ShareCopy.TRY_AGAIN,
                        onClick = onRetry,
                        tone = ButtonTone.Outlined
                    )
                    TasselButton(text = ShareCopy.CLOSE, onClick = onClose, tone = ButtonTone.Text)
                }
            }

            SharePhase.Starting -> Unit
        }
    }
}

/** The status of the card, announced when it changes: politely when saved, at once when not. */
@Composable
private fun StatusLine(text: String, failed: Boolean) {
    val colors = tasselColors()
    // Saved is said in ink, with the check icon; red marks a failure only.
    val color = if (failed) colors.error else colors.text
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {
            liveRegion = if (failed) LiveRegionMode.Assertive else LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (failed) StatusIcons.Failed else StatusIcons.Done,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
        Text(
            text = text,
            color = color,
            fontSize = DesignTokens.Type.textSm,
            lineHeight = DesignTokens.Type.textSm * BODY_LEADING,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * The page title, or what stands in its place, cut at three lines so the confirmation stays a
 * glance. A screen reader still reads the whole title.
 */
@Composable
private fun TitleLine(text: String) {
    Text(
        text = text,
        color = tasselColors().text,
        fontSize = DesignTokens.Type.textMd,
        lineHeight = DesignTokens.Type.textMd * TITLE_LEADING,
        fontWeight = FontWeight.Medium,
        maxLines = TITLE_MAX_LINES,
        overflow = TextOverflow.Ellipsis
    )
}

/** The link or the site, cut at two lines; a screen reader still reads the whole link. */
@Composable
private fun LinkLine(text: String) {
    Text(
        text = text,
        color = tasselColors().textSecondary,
        fontSize = DesignTokens.Type.textSm,
        lineHeight = DesignTokens.Type.textSm * BODY_LEADING,
        maxLines = LINK_MAX_LINES,
        overflow = TextOverflow.Ellipsis
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2)
    ) { content() }
}

/** Leading of titles and of body text, from the type scale of the design. */
private const val TITLE_LEADING = 1.25f
private const val BODY_LEADING = 1.45f

private const val TITLE_MAX_LINES = 3
private const val LINK_MAX_LINES = 2

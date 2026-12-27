package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.ui.DeleteNotice
import xyz.graphitenerd.tassel.ui.bookmarkRowTitle
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord
import xyz.graphitenerd.tassel.ui.foldersheet.UndoFallback
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * Tassel's snackbar: a short message in ink with an optional underlined action such as Undo.
 *
 * Draw it inside a Material 3 `SnackbarHost(hostState) { TasselSnackbar(it) }`. The host owns the
 * timing and the motion: it fades the snackbar in and out, and it lengthens the time on screen when
 * an accessibility service is on, so a person using TalkBack can reach the action.
 */
@Composable
fun TasselSnackbar(data: SnackbarData, modifier: Modifier = Modifier) {
    val colors = tasselColors()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    Row(
        modifier = modifier
            .padding(horizontal = DesignTokens.Space.gutter, vertical = DesignTokens.Space.space2)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.text)
            .heightIn(min = DesignTokens.Size.sizeControl)
            .padding(start = DesignTokens.Space.space4, end = DesignTokens.Space.space1),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = data.visuals.message,
            color = colors.ground,
            fontSize = DesignTokens.Type.textSm,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = DesignTokens.Space.space3)
        )
        val action = data.visuals.actionLabel
        if (action != null) {
            Box(
                modifier = Modifier
                    .focusOutline()
                    .clickable(role = Role.Button) { data.performAction() }
                    .heightIn(min = DesignTokens.Size.sizeTarget)
                    .padding(horizontal = DesignTokens.Space.space3),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = action,
                    color = colors.ground,
                    fontSize = DesignTokens.Type.textSm,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            }
        }
    }
}

/**
 * Says in [host] what [notice] is about: a delete, with Undo, or a failure. Then it calls
 * [onDeleteSnackbarDone]. Keyed on the notice, so one delete shows one snackbar however often the
 * screen recomposes, and a newer one takes its place at once.
 */
@Composable
fun DeleteSnackbar(
    host: SnackbarHostState,
    notice: DeleteNotice?,
    onUndoDelete: (Deletion) -> Unit,
    onDeleteSnackbarDone: (DeleteNotice) -> Unit
) {
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        val deletion = notice.deletion
        val result = when {
            deletion == null -> host.showSnackbar(DELETE_FAILED)

            notice.undoFailed -> host.showSnackbar(
                message = UNDO_FAILED,
                actionLabel = FolderSheetCopy.TRY_AGAIN,
                duration = SnackbarDuration.Long
            )

            else -> host.showSnackbar(
                message = deletedMessage(deletion),
                actionLabel = FolderSheetCopy.UNDO,
                duration = SnackbarDuration.Long
            )
        }
        if (deletion != null && result == SnackbarResult.ActionPerformed) onUndoDelete(deletion)
        onDeleteSnackbarDone(notice)
    }
}

/** One bookmark is named; with folders among them, they are items. */
private fun deletedMessage(deletion: Deletion): String = when {
    deletion.folders.isNotEmpty() ->
        if (deletion.size == 1) "Deleted 1 item" else "Deleted ${deletion.size} items"

    deletion.size == 1 -> "Deleted “${bookmarkRowTitle(deletion.bookmarks.first()).text}”"

    else -> "Deleted ${deletion.size} bookmarks"
}

internal const val DELETE_FAILED = "Couldn’t delete. Nothing was changed. Try again."
internal const val UNDO_FAILED = "Couldn’t undo the delete. Nothing was brought back."

/**
 * Says in [host] that [lastMove] went through, with Undo, and that an undo had to send bookmarks to
 * Home ([undoFallback]). Each is keyed on its id, so one move shows one snackbar.
 */
@Composable
fun MoveSnackbars(
    host: SnackbarHostState,
    lastMove: MoveRecord?,
    undoFallback: UndoFallback?,
    onUndoMove: (MoveRecord) -> Unit,
    onMoveSnackbarDone: () -> Unit
) {
    LaunchedEffect(lastMove?.id) {
        if (lastMove == null) return@LaunchedEffect
        val result = host.showSnackbar(
            message = FolderSheetCopy.moved(lastMove),
            actionLabel = FolderSheetCopy.UNDO,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) onUndoMove(lastMove) else onMoveSnackbarDone()
    }
    LaunchedEffect(undoFallback?.id) {
        if (undoFallback == null) return@LaunchedEffect
        host.showSnackbar(FolderSheetCopy.undoFellBack(undoFallback.count))
    }
}

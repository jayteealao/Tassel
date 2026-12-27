package xyz.graphitenerd.tassel.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import xyz.graphitenerd.tassel.model.Bookmark

/**
 * The bookmark row of every list: a [BookmarkCard] in a [SwipeBox]. A swipe right edits and a swipe
 * left deletes; a tap opens the link in the browser, after [onOpen]. In [selectionMode] the row does
 * not swipe and a tap calls [onToggle]. A long press is the screen's own in both modes, because
 * while selecting each screen makes something else of it.
 */
@Composable
fun BookmarkRow(
    bookmark: Bookmark,
    isSelected: Boolean,
    selectionMode: Boolean,
    onOpen: (Bookmark) -> Unit,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Bookmark) -> Unit,
    modifier: Modifier = Modifier,
    query: String = "",
    folderLabel: String? = null
) {
    val context = LocalContext.current
    val edit = { onEdit(bookmark.id) }
    val delete = { onDelete(bookmark) }
    SwipeBox(modifier = modifier, onDelete = delete, onEdit = edit, enabled = !selectionMode) {
        BookmarkCard(
            bookmark = bookmark,
            isSelected = isSelected,
            selectionEnabled = selectionMode,
            accessibilityActions =
                if (selectionMode) emptyList() else rowSwipeActions(edit, delete),
            query = query,
            folderLabel = folderLabel,
            onClick = {
                if (selectionMode) {
                    onToggle()
                } else {
                    onOpen(bookmark)
                    context.startActivity(Intent(Intent.ACTION_VIEW, bookmark.rawUrl.toUri()))
                }
            },
            onLongPress = onLongPress
        )
    }
}

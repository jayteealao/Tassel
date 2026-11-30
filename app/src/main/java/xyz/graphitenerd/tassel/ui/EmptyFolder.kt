package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import xyz.graphitenerd.tassel.ui.components.ButtonTone
import xyz.graphitenerd.tassel.ui.components.TasselButton
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * What an empty bookmark list says: by default that there is nothing yet, how bookmarks arrive,
 * and, when [onAddBookmark] is given, a button to add one. A screen with its own reason for being
 * empty (no search match, an empty collection) passes its own [title], [body], [icon] and
 * [actionLabel]; the button then runs [onAddBookmark], whatever its words. With
 * [onSecondaryAction] a second outlined button, [secondaryActionLabel], sits beside the first.
 */
@Composable
fun EmptyBookmarkFolder(
    modifier: Modifier = Modifier,
    onAddBookmark: (() -> Unit)? = null,
    title: String = "No bookmarks yet",
    body: String = "Share a link to Tassel from your browser or any app, or add one here. " +
        "New bookmarks show up first.",
    icon: ImageVector = Icons.Outlined.BookmarkAdd,
    actionLabel: String = "Add a bookmark",
    actionIcon: ImageVector? = Icons.Outlined.Add,
    secondaryActionLabel: String? = null,
    secondaryActionIcon: ImageVector? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    val colors = tasselColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = DesignTokens.Space.space6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space4)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
        Text(
            text = title,
            color = colors.text,
            fontSize = DesignTokens.Type.textLg,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = body,
            color = colors.textSecondary,
            fontSize = DesignTokens.Type.textMd,
            textAlign = TextAlign.Center
        )
        if (onSecondaryAction != null && secondaryActionLabel != null) {
            // Two actions wrap onto two lines when large text leaves no room for both.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(
                    DesignTokens.Space.space2,
                    Alignment.CenterHorizontally
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2)
            ) {
                if (onAddBookmark != null) {
                    TasselButton(
                        text = actionLabel,
                        onClick = onAddBookmark,
                        tone = ButtonTone.Outlined,
                        icon = actionIcon
                    )
                }
                TasselButton(
                    text = secondaryActionLabel,
                    onClick = onSecondaryAction,
                    tone = ButtonTone.Outlined,
                    icon = secondaryActionIcon
                )
            }
        } else if (onAddBookmark != null) {
            TasselButton(
                text = actionLabel,
                onClick = onAddBookmark,
                tone = ButtonTone.Outlined,
                icon = actionIcon
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun previewEF() {
    TasselTheme(darkTheme = false) {
        EmptyBookmarkFolder(onAddBookmark = {})
    }
}

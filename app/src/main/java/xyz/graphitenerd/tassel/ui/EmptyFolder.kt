package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
 * What an empty bookmark list says: that there is nothing yet, how bookmarks arrive, and, when
 * [onAddBookmark] is given, a button to add one.
 */
@Composable
fun EmptyBookmarkFolder(modifier: Modifier = Modifier, onAddBookmark: (() -> Unit)? = null) {
    val colors = tasselColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = DesignTokens.Space.space6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space4)
    ) {
        Icon(
            imageVector = Icons.Outlined.BookmarkAdd,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
        Text(
            text = "No bookmarks yet",
            color = colors.text,
            fontSize = DesignTokens.Type.textLg,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "Share a link to Tassel from your browser or any app, or add one here. " +
                "New bookmarks show up first.",
            color = colors.textSecondary,
            fontSize = DesignTokens.Type.textMd,
            textAlign = TextAlign.Center
        )
        if (onAddBookmark != null) {
            TasselButton(
                text = "Add a bookmark",
                onClick = onAddBookmark,
                tone = ButtonTone.Outlined,
                icon = Icons.Outlined.Add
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

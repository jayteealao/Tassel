package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import xyz.graphitenerd.tassel.ui.components.focusOutline
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/**
 * The top bar while rows are selected: "Clear selection" (the way out), "<n> selected", then
 * "Select all" when the screen offers it, "Move to folder" and "Delete", over a 1 dp ink rule
 * inside the gutter. The count is announced as it changes.
 */
@Composable
fun SelectionTopBar(
    selectedCount: Int,
    onCloseSelection: () -> Unit,
    onDelete: () -> Unit,
    onMoveToFolder: () -> Unit,
    onSelectAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    Column(modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DesignTokens.Size.sizeTarget + DesignTokens.Space.space3)
                .padding(horizontal = DesignTokens.Space.space1),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SelectionAction(Icons.Filled.Close, "Clear selection", onCloseSelection)
            Text(
                text = "$selectedCount selected",
                color = colors.text,
                fontSize = DesignTokens.Type.textLg,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = DesignTokens.Space.space2)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
            if (onSelectAll != null) {
                SelectionAction(Icons.Outlined.SelectAll, "Select all", onSelectAll)
            }
            SelectionAction(Icons.Outlined.FolderOpen, "Move to folder", onMoveToFolder)
            SelectionAction(Icons.Outlined.Delete, "Delete", onDelete)
        }
        Box(
            Modifier
                .padding(horizontal = DesignTokens.Space.gutter)
                .fillMaxWidth()
                .height(DesignTokens.Radius.hairlineWidth)
                .background(colors.hairline)
        )
    }
}

/** A 48 dp action of the selection bar; [label] is its spoken name. */
@Composable
private fun SelectionAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(DesignTokens.Size.sizeTarget)
            .focusOutline()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tasselColors().text,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
    }
}

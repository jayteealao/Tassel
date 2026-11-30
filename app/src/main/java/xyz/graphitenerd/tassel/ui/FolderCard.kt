package xyz.graphitenerd.tassel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Folder
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.ui.components.focusOutline
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.foldersheet.FolderRowUi
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

@OptIn(ExperimentalMaterialApi::class, ExperimentalFoundationApi::class)
@Composable
fun FolderCard(
    folder: BookmarkFolder,
    onClick: () -> Unit = {},
    isSelected: Boolean = false,
    selectionEnabled: Boolean = false,
    onLongPress: () -> Unit = {}
) {
    Card(
        onClick = {
            if (selectionEnabled) {
                onLongPress()
            } else {
                onClick()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .wrapContentHeight()
            .combinedClickable(
                onClick = { /* Handled by Card's onClick */ },
                onLongClick = onLongPress
            )
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, Color.Black, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            ),
        elevation = 0.dp,
        shape = RectangleShape
    ) {
        Column() {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                // Selection checkbox
                AnimatedVisibility(
                    visible = selectionEnabled,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    SelectionCheckbox(
                        isSelected = isSelected,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }

                Icon(
                    imageVector = FontAwesomeIcons.Solid.Folder,
                    contentDescription = "folder icon",
                    modifier = Modifier
                        .size(48.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                )
                val untitled = FolderSheetCopy.isUntitled(folder.id, folder.name)
                val label = FolderSheetCopy.displayName(folder.id, folder.name)
                Text(
                    text = if (untitled) label else label.uppercase(),
                    style = LocalTextStyle.current.copy(
                        fontWeight = if (untitled) FontWeight.Medium else FontWeight.Black,
                        fontStyle = if (untitled) FontStyle.Italic else FontStyle.Normal,
                        letterSpacing = if (untitled) 0.sp else 1.2.sp
                    )
                )
            }
            Divider(
                modifier = Modifier.padding(horizontal = 2.dp),
                color = Color.Black
            )
        }
    }
}

/**
 * A folder row of the folder sheet: a radio row that picks the folder, and a separate chevron that
 * opens it, shown only when it has subfolders. The picked row shows a check on a soft ground.
 */
@Composable
fun FolderSheetRow(
    row: FolderRowUi,
    selected: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = tasselColors()
    Column(
        modifier
            .fillMaxWidth()
            .background(if (selected) colors.accentSoft else colors.surfaceRaised)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = DesignTokens.Space.gutter,
                    end = if (row.hasSubfolders) DesignTokens.Space.space1 else DesignTokens.Space.gutter,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .focusOutline()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                    .heightIn(min = DesignTokens.Size.sizeControl + DesignTokens.Space.space4)
                    .padding(vertical = DesignTokens.Space.space2),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = colors.text,
                    modifier = Modifier.size(DesignTokens.Size.sizeIcon + DesignTokens.Space.space2),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1),
                ) {
                    Text(
                        text = if (row.untitled) row.label else row.label.uppercase(),
                        color = if (row.untitled) colors.textSecondary else colors.text,
                        fontSize = DesignTokens.Type.textMd,
                        lineHeight = DesignTokens.Type.textMd * 1.25f,
                        fontWeight = if (row.untitled) FontWeight.Medium else FontWeight.Black,
                        fontStyle = if (row.untitled) FontStyle.Italic else FontStyle.Normal,
                        // Read the name as written, not as capitals.
                        modifier = Modifier.clearAndSetSemantics { contentDescription = row.label },
                    )
                    Text(
                        text = row.countLine,
                        color = colors.textSecondary,
                        fontSize = DesignTokens.Type.textSm,
                    )
                }
                AnimatedVisibility(
                    visible = selected,
                    enter = fadeIn(tween(DesignTokens.Motion.durationFast)),
                    exit = fadeOut(tween(DesignTokens.Motion.durationFast)),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(DesignTokens.Size.sizeIcon),
                    )
                }
            }
            if (row.hasSubfolders) {
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier
                        .focusOutline()
                        .size(DesignTokens.Size.sizeTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = FolderSheetCopy.openFolder(row.label),
                        tint = colors.text,
                    )
                }
            }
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

@Preview
@Composable
fun previewSelectFolder() {
    FolderCard(folder = BookmarkFolder(id = 1, name = "home", parentId = null), onClick = {})
}

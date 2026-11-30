package xyz.graphitenerd.tassel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import xyz.graphitenerd.tassel.ui.components.focusOutline
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.foldersheet.FolderRowUi
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * A folder in the Folders list: a flat row with the folder glyph, the name in heavy capitals (at
 * most two lines), the count under it, a chevron when the folder holds folders, and an ink rule
 * below. The list around it supplies the gutter. A tap opens the folder and a long press starts
 * selection; in selection mode a tap selects, a check shows and a selected row takes the soft
 * ground. The row is read as "<name>, <count>", with the name as written, not as capitals.
 *
 * On a wide window the folder list marks the folder shown beside it: an [isOpen] row takes the soft
 * ground and is announced as selected, outside selection mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderCard(
    row: FolderRowUi,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    selectionEnabled: Boolean = false,
    onClick: () -> Unit = {},
    onLongPress: () -> Unit = {},
    isOpen: Boolean = false
) {
    val colors = tasselColors()
    val marked = if (selectionEnabled) isSelected else isOpen
    Column(
        modifier
            .fillMaxWidth()
            .background(if (marked) colors.accentSoft else colors.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .focusOutline()
                .combinedClickable(
                    onClickLabel = if (selectionEnabled) null else FolderSheetCopy.OPEN,
                    role = Role.Button,
                    onClick = if (selectionEnabled) onLongPress else onClick,
                    onLongClick = onLongPress
                )
                .clearAndSetSemantics {
                    contentDescription = "${row.label}, ${row.countLine}"
                    if (selectionEnabled || isOpen) selected = marked
                }
                .heightIn(min = DesignTokens.Size.sizeControl + DesignTokens.Space.space4)
                .padding(vertical = DesignTokens.Space.space2),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = selectionEnabled,
                enter = fadeIn(tween(DesignTokens.Motion.durationFast)) +
                    scaleIn(tween(DesignTokens.Motion.durationFast)),
                exit = fadeOut(tween(DesignTokens.Motion.durationFast)) +
                    scaleOut(tween(DesignTokens.Motion.durationFast))
            ) {
                SelectionCheckbox(isSelected = isSelected)
            }
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier.size(DesignTokens.Size.sizeIcon + DesignTokens.Space.space2)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)
            ) {
                Text(
                    text = if (row.untitled) row.label else row.label.uppercase(),
                    color = if (row.untitled) colors.textSecondary else colors.text,
                    fontSize = DesignTokens.Type.textMd,
                    lineHeight = DesignTokens.Type.textMd * 1.25f,
                    fontWeight = if (row.untitled) FontWeight.Medium else FontWeight.Black,
                    fontStyle = if (row.untitled) FontStyle.Italic else FontStyle.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = row.countLine,
                    color = colors.textSecondary,
                    fontSize = DesignTokens.Type.textSm
                )
            }
            if (row.hasSubfolders) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.text,
                    modifier = Modifier
                        .testTag(FOLDER_CHEVRON_TAG)
                        .size(DesignTokens.Size.sizeIcon)
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Radius.hairlineWidth)
                .background(colors.hairline)
        )
    }
}

/** The test tag of the chevron a folder row shows when the folder holds folders. */
const val FOLDER_CHEVRON_TAG = "folder-chevron"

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
    modifier: Modifier = Modifier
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
                    end = if (row.hasSubfolders) {
                        DesignTokens.Space.space1
                    } else {
                        DesignTokens.Space.gutter
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .focusOutline()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                    .heightIn(min = DesignTokens.Size.sizeControl + DesignTokens.Space.space4)
                    .padding(vertical = DesignTokens.Space.space2),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = colors.text,
                    modifier = Modifier.size(
                        DesignTokens.Size.sizeIcon + DesignTokens.Space.space2
                    )
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)
                ) {
                    Text(
                        text = if (row.untitled) row.label else row.label.uppercase(),
                        color = if (row.untitled) colors.textSecondary else colors.text,
                        fontSize = DesignTokens.Type.textMd,
                        lineHeight = DesignTokens.Type.textMd * 1.25f,
                        fontWeight = if (row.untitled) FontWeight.Medium else FontWeight.Black,
                        fontStyle = if (row.untitled) FontStyle.Italic else FontStyle.Normal,
                        // Read the name as written, not as capitals.
                        modifier = Modifier.clearAndSetSemantics { contentDescription = row.label }
                    )
                    Text(
                        text = row.countLine,
                        color = colors.textSecondary,
                        fontSize = DesignTokens.Type.textSm
                    )
                }
                AnimatedVisibility(
                    visible = selected,
                    enter = fadeIn(tween(DesignTokens.Motion.durationFast)),
                    exit = fadeOut(tween(DesignTokens.Motion.durationFast))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                    )
                }
            }
            if (row.hasSubfolders) {
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier
                        .focusOutline()
                        .size(DesignTokens.Size.sizeTarget)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = FolderSheetCopy.openFolder(row.label),
                        tint = colors.text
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
fun previewFolderCard() {
    TasselTheme {
        FolderCard(
            row = FolderRowUi(
                id = 2,
                label = "Programming",
                untitled = false,
                countLine = FolderSheetCopy.countLine(16, 19),
                hasSubfolders = true
            )
        )
    }
}

package xyz.graphitenerd.tassel.screens.create

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Divider
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Folder
import compose.icons.fontawesomeicons.solid.Font
import compose.icons.fontawesomeicons.solid.Link
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.FileTree
import xyz.graphitenerd.tassel.ui.components.focusOutline
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

@Composable
fun UrlFieldSection(
    value: String,
    isLoading: Boolean,
    error: String?,
    onValueChange: (String) -> Unit
) {
    Column {
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = value,
            onValueChange = onValueChange,
            textStyle = MaterialTheme.typography.body1,
            label = { Text("URL") },
            leadingIcon = {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Link,
                    contentDescription = "URL",
                    tint = tasselColors().text,
                    modifier = Modifier.size(20.dp)
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = TextFieldDefaults.outlinedTextFieldColors(
                unfocusedBorderColor = tasselColors().border,
                focusedBorderColor = tasselColors().focus,
                backgroundColor = tasselColors().surface
            )
        )

        if (isLoading) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Fetching title & preview...",
                style = MaterialTheme.typography.caption,
                color = tasselColors().textSecondary
            )
        } else if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.caption,
                color = tasselColors().textSecondary
            )
        }
    }
}

@Composable
fun TitleFieldSection(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(),
        value = value,
        onValueChange = onValueChange,
        textStyle = MaterialTheme.typography.body1,
        label = { Text("Title (optional)") },
        leadingIcon = {
            Icon(
                imageVector = FontAwesomeIcons.Solid.Font,
                contentDescription = "Title",
                tint = tasselColors().text,
                modifier = Modifier.size(20.dp)
            )
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.outlinedTextFieldColors(
            unfocusedBorderColor = tasselColors().border,
            focusedBorderColor = tasselColors().focus,
            backgroundColor = tasselColors().surface
        )
    )
}

/**
 * The folder field: "Save in" over the folder the bookmark saves in. Tapping it opens the folder
 * sheet; a screen reader hears it as one button, "Save in: <folder>".
 */
@Composable
fun FolderSelectorRow(selectedFolder: FileTree?, onClick: () -> Unit) {
    val colors = tasselColors()
    val label = selectedFolder?.folderName ?: FolderSheetCopy.HOME
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.Size.sizeTarget)
            .clip(shape)
            .border(DesignTokens.Radius.borderWidth, colors.border, shape)
            .background(colors.surface, shape)
            .focusOutline(shape)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = FolderSheetCopy.saveInSpoken(label)
                role = Role.Button
            }
            .padding(horizontal = DesignTokens.Space.space3, vertical = DesignTokens.Space.space2),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = FontAwesomeIcons.Solid.Folder,
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon - DesignTokens.Space.space1)
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = FolderSheetCopy.SAVE_IN,
                fontSize = DesignTokens.Type.textSm,
                color = colors.textSecondary
            )
            Text(
                text = label,
                fontWeight = FontWeight.Medium,
                fontSize = DesignTokens.Type.textMd,
                color = colors.text
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
    }
}

@Composable
fun BookmarkPreview(show: Boolean, bookmark: Bookmark?, modifier: Modifier = Modifier) {
    if (show && bookmark != null) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier.background(tasselColors().surface)
        ) {
            BookmarkCard(bookmark = bookmark)
            Divider(color = tasselColors().hairline)
        }
    }
}

@Composable
fun PreviewSection(isLoading: Boolean, bookmark: Bookmark?) {
    Column(
        modifier = Modifier
            .wrapContentHeight()
            .fillMaxWidth()
    ) {
        Text(
            text = "Preview",
            style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
            color = tasselColors().text
        )
        Spacer(Modifier.height(8.dp))

        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tasselColors().surface)
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Loading preview...",
                        style = MaterialTheme.typography.caption,
                        color = tasselColors().textSecondary
                    )
                }
                Divider(color = tasselColors().hairline)
            }

            bookmark != null -> {
                BookmarkCard(bookmark = bookmark)
                Divider(color = tasselColors().hairline)
            }

            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Preview will appear after entering a URL",
                        style = MaterialTheme.typography.caption,
                        color = tasselColors().textSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun PrimaryActionBar(
    isSaving: Boolean,
    isEnabled: Boolean,
    saveError: String?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tasselColors().surface)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        if (!saveError.isNullOrBlank()) {
            Text(
                text = saveError,
                style = MaterialTheme.typography.caption,
                color = tasselColors().error,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        Button(
            onClick = onClick,
            enabled = isEnabled && !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = tasselColors().accent,
                contentColor = tasselColors().textOnAccent,
                disabledBackgroundColor = tasselColors().surfaceSunken,
                disabledContentColor = tasselColors().textSecondary
            ),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            Text(
                text = if (isSaving) "Saving..." else "Save bookmark",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

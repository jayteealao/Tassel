package xyz.graphitenerd.tassel.screens.create

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.BookmarkCard
import xyz.graphitenerd.tassel.ui.components.ButtonTone
import xyz.graphitenerd.tassel.ui.components.SkeletonRow
import xyz.graphitenerd.tassel.ui.components.TasselButton
import xyz.graphitenerd.tassel.ui.components.TasselListItem
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** Body text in fields: 1.45 leading, as the type scale sets for body. */
private const val BODY_LEADING = 1.45f

/**
 * A text field of a form: [label] above a bordered box with [icon] and the text. The box takes
 * the focus colour and a raised ground while focused, a sunken ground when not [enabled], and the
 * error colour with [error] spoken and shown under it. [multiLine] grows the box to three lines.
 * [placeholder] shows while the field is empty.
 */
@Composable
fun FormTextField(
    state: TextFieldState,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    multiLine: Boolean = false,
    placeholder: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    val colors = tasselColors()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    val borderColor = when {
        !enabled -> colors.hairline
        error != null -> colors.error
        focused -> colors.focus
        else -> colors.border
    }
    // Focus doubles the edge, so a field that shows an error still shows where focus is.
    val edgeWidth = DesignTokens.Radius.borderWidth * (if (focused && enabled) 2 else 1)
    val ground = when {
        !enabled -> colors.surfaceSunken
        focused -> colors.surfaceRaised
        else -> colors.surface
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)) {
        BasicTextField(
            state = state,
            enabled = enabled,
            keyboardOptions = keyboardOptions,
            lineLimits = if (multiLine) {
                TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 3)
            } else {
                TextFieldLineLimits.SingleLine
            },
            textStyle = TextStyle(
                color = if (enabled) colors.text else colors.textSecondary,
                fontSize = DesignTokens.Type.textMd,
                lineHeight = DesignTokens.Type.textMd * BODY_LEADING
            ),
            cursorBrush = SolidColor(colors.text),
            interactionSource = interaction,
            // The label is drawn inside the field's decorator, so a screen reader reads it as the
            // field's name together with the text typed in it, and a tap on it focuses the field.
            // The padding sits inside the field, so the whole box height is its touch target.
            decorator = TextFieldDecorator { innerTextField ->
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)) {
                    Text(
                        text = label,
                        color = colors.text,
                        fontSize = DesignTokens.Type.textSm,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTokens.Size.sizeControl)
                            .clip(shape)
                            .background(ground)
                            .border(edgeWidth, borderColor, shape)
                            .padding(horizontal = DesignTokens.Space.space3),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2),
                        verticalAlignment = if (multiLine) Alignment.Top else Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (enabled) colors.text else colors.textSecondary,
                            modifier = Modifier
                                .then(if (multiLine) Modifier.padding(top = DesignTokens.Space.space3) else Modifier)
                                .size(DesignTokens.Size.sizeIcon)
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = DesignTokens.Size.sizeControl)
                                .padding(vertical = DesignTokens.Space.space3)) {
                            if (state.text.isEmpty() && placeholder != null) {
                                Text(
                                    text = placeholder,
                                    color = colors.textSecondary,
                                    fontSize = DesignTokens.Type.textMd,
                                    maxLines = if (multiLine) 3 else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .semantics { if (error != null) error(error) }
        )
        if (error != null) {
            Text(
                text = error,
                color = colors.error,
                fontSize = DesignTokens.Type.textSm,
                modifier = Modifier.clearAndSetSemantics { }
            )
        }
    }
}

/**
 * The "Save in" field: the folder the bookmark is saved in, [label], in bold under "Save in", and
 * a chevron. Tapping it opens the folder sheet to choose another. Not [enabled] while the form loads.
 */
@Composable
fun FolderSelectorRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = tasselColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    val ground = when {
        !enabled || pressed || hovered -> colors.surfaceSunken
        else -> colors.surface
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusOutline(shape)
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = "Change folder",
                onClick = onClick
            )
            .background(ground)
            .border(
                DesignTokens.Radius.borderWidth,
                if (enabled) colors.border else colors.hairline,
                shape
            )
            .heightIn(min = DesignTokens.Size.sizeControl)
            .padding(
                start = DesignTokens.Space.space3,
                end = DesignTokens.Space.space2,
                top = DesignTokens.Space.space2,
                bottom = DesignTokens.Space.space2
            ),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val ink = if (enabled) colors.text else colors.textSecondary
        Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = FolderSheetCopy.SAVE_IN,
                color = colors.textSecondary,
                fontSize = DesignTokens.Type.textSm
            )
            Text(
                text = label,
                color = ink,
                fontSize = DesignTokens.Type.textMd,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
    }
}

/** "Paste link": fills the Link field with [link], a web link found on the clipboard. */
@Composable
fun PasteLinkRow(link: String, onPaste: () -> Unit, modifier: Modifier = Modifier) {
    TasselListItem(
        headline = "Paste link",
        supporting = "$link from your clipboard",
        leadingIcon = Icons.Filled.Link,
        onClick = onPaste,
        modifier = modifier
    )
}

/** What the Preview of a new bookmark shows. */
sealed interface PreviewUi {
    /** The row the bookmark will be in the lists. */
    data class Row(val bookmark: Bookmark) : PreviewUi

    /** The page is being fetched. */
    data object Loading : PreviewUi

    /** No link yet. */
    data object Empty : PreviewUi

    /** The text is not a web link. */
    data object Invalid : PreviewUi
}

/** The Preview of a new bookmark: the "Preview" label, then the real row, or what stands for it. */
@Composable
fun PreviewSection(state: PreviewUi, modifier: Modifier = Modifier) {
    val colors = tasselColors()
    Column(modifier.fillMaxWidth()) {
        Text(
            text = "Preview",
            color = colors.text,
            fontSize = DesignTokens.Type.textMd,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .padding(top = DesignTokens.Space.space5, bottom = DesignTokens.Space.space2)
                .semantics { heading() }
        )
        when (state) {
            is PreviewUi.Row -> BookmarkCard(bookmark = state.bookmark)

            PreviewUi.Loading -> Column(Modifier.semantics { contentDescription = "Loading" }) {
                SkeletonRow()
            }

            PreviewUi.Empty -> PreviewNote("Paste or type a link to see how it will look.")

            PreviewUi.Invalid -> PreviewNote("No preview until the link works.")
        }
    }
}

@Composable
private fun PreviewNote(text: String) {
    Text(
        text = text,
        color = tasselColors().textSecondary,
        fontSize = DesignTokens.Type.textSm,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DesignTokens.Space.space4)
    )
}

/** The foot of a form: an ink rule over the full-width primary button [label]. */
@Composable
fun FormFoot(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = tasselColors()
    Column(modifier.fillMaxWidth().background(colors.surfaceRaised)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Radius.hairlineWidth)
                .background(colors.hairline)
        )
        Box(
            Modifier.padding(
                start = DesignTokens.Space.space4,
                end = DesignTokens.Space.space4,
                top = DesignTokens.Space.space3,
                bottom = DesignTokens.Space.space4
            )
        ) {
            TasselButton(
                text = label,
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                tone = ButtonTone.Filled,
                enabled = enabled
            )
        }
    }
}

package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import xyz.graphitenerd.tassel.ui.components.focusOutline
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.ClearColor
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The two top-level places of the app. */
enum class ToggleButtonState {
    FOLDERS,
    RECENTS
}

/**
 * The bottom bar of Recents and Folders: two bordered buttons with a hard offset shadow. The
 * [current] one is filled with ink and shows its icon beside its label. Each button is a tab that
 * screen readers name by its label and announce as selected or not.
 */
@Composable
fun BottomNavButton(
    current: ToggleButtonState,
    onRecents: () -> Unit,
    onFolders: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(tasselColors().ground)
            .padding(
                start = DesignTokens.Space.space4,
                end = DesignTokens.Space.space4,
                top = DesignTokens.Space.space3,
                bottom = DesignTokens.Space.space4
            )
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(
            DesignTokens.Space.space1,
            Alignment.CenterHorizontally
        )
    ) {
        val itemModifier = Modifier
            .weight(1f)
            .widthIn(max = NAV_ITEM_MAX_WIDTH)
        NavBarItem(
            label = "Recents",
            icon = Icons.Outlined.History,
            selected = current == ToggleButtonState.RECENTS,
            onClick = onRecents,
            modifier = itemModifier
        )
        NavBarItem(
            label = "Folders",
            icon = Icons.Outlined.Folder,
            selected = current == ToggleButtonState.FOLDERS,
            onClick = onFolders,
            modifier = itemModifier
        )
    }
}

@Composable
private fun NavBarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    val shadowOffset = if (pressed) SHADOW_PRESSED else SHADOW_RAISED
    val shadowColor = colors.shadow
    val radius = DesignTokens.Radius.radiusSm
    val content = if (selected) colors.textOnAccent else colors.text

    Row(
        modifier = modifier
            .drawBehind {
                val offset = shadowOffset.toPx()
                drawRoundRect(
                    color = shadowColor,
                    topLeft = Offset(offset, offset),
                    size = size,
                    cornerRadius = CornerRadius(radius.toPx())
                )
            }
            .focusOutline(shape)
            .clip(shape)
            .background(if (selected) colors.accent else colors.surface)
            .background(if (pressed) content.copy(alpha = PRESSED_WASH) else ClearColor)
            .border(
                DesignTokens.Radius.borderWidth,
                if (selected) colors.accent else colors.border,
                shape
            )
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .heightIn(min = DesignTokens.Size.sizeTarget)
            .padding(horizontal = DesignTokens.Space.space3, vertical = DesignTokens.Space.space2),
        horizontalArrangement = Arrangement.spacedBy(
            DesignTokens.Space.space2,
            Alignment.CenterHorizontally
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(DesignTokens.Size.sizeIcon)
            )
        }
        Text(
            text = label,
            color = content,
            fontSize = DesignTokens.Type.textMd,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

/** The widest a bar button grows on a wide phone. */
private val NAV_ITEM_MAX_WIDTH = 156.dp
private val SHADOW_RAISED = 3.dp
private val SHADOW_PRESSED = 1.dp
private const val PRESSED_WASH = 0.16f

@Preview
@Composable
fun prevBNB() {
    TasselTheme(darkTheme = false) {
        BottomNavButton(ToggleButtonState.RECENTS, onRecents = {}, onFolders = {})
    }
}

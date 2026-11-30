package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import xyz.graphitenerd.tassel.ui.theme.ClearColor
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.ElevationTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** The two top-level places of the app. */
enum class ToggleButtonState {
    FOLDERS,
    RECENTS,

    /** Settings, a place of the rail only; the bottom bar never shows it as current. */
    SETTINGS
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
    val shadowOffset = if (pressed) ElevationTokens.shadowPressedOffset else ElevationTokens.shadowRaisedOffset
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

/**
 * The rail form of the main navigation, for wide windows when the person picks it in Settings: the
 * Material navigation rail at the start edge, on the surface with a hairline at its end. Recents
 * and Folders sit at the top and Settings at its foot. Each item is an icon in a pill over its
 * label; the [current] one has its pill filled with the soft accent and its label in ink. Each item
 * is a tab of at least 48 dp that screen readers name by its label and announce as selected or not.
 */
@Composable
fun NavRail(
    current: ToggleButtonState,
    onRecents: () -> Unit,
    onFolders: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    val hairline = colors.hairline
    NavigationRail(
        // The rail's surface paints its own ground, so the end hairline is drawn over it.
        modifier = modifier.drawWithContent {
            drawContent()
            val width = DesignTokens.Radius.hairlineWidth.toPx()
            val x = if (layoutDirection == LayoutDirection.Ltr) {
                size.width - width / 2
            } else {
                width / 2
            }
            drawLine(hairline, Offset(x, 0f), Offset(x, size.height), width)
        },
        containerColor = colors.surface,
        contentColor = colors.text,
        // The frame already keeps its content clear of the system bars.
        windowInsets = WindowInsets(0)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = DesignTokens.Space.space4)
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space4),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NavRailItem(
                label = "Recents",
                icon = Icons.Outlined.History,
                selected = current == ToggleButtonState.RECENTS,
                onClick = onRecents
            )
            NavRailItem(
                label = "Folders",
                icon = Icons.Outlined.Folder,
                selected = current == ToggleButtonState.FOLDERS,
                onClick = onFolders
            )
            Spacer(Modifier.weight(1f))
            NavRailItem(
                label = "Settings",
                icon = Icons.Outlined.Settings,
                selected = current == ToggleButtonState.SETTINGS,
                onClick = onSettings
            )
        }
    }
}

@Composable
private fun NavRailItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val colors = tasselColors()
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(imageVector = icon, contentDescription = null) },
        label = {
            Text(text = label, fontSize = DesignTokens.Type.textXs, fontWeight = FontWeight.Medium)
        },
        alwaysShowLabel = true,
        colors = NavigationRailItemDefaults.colors(
            // The current item is an ink-filled pill, as the current tab of the bottom bar is.
            selectedIconColor = colors.textOnAccent,
            selectedTextColor = colors.text,
            indicatorColor = colors.accent,
            unselectedIconColor = colors.textSecondary,
            unselectedTextColor = colors.textSecondary
        ),
        modifier = Modifier.focusOutline().heightIn(min = DesignTokens.Size.sizeTarget)
    )
}

/** The widest a bar button grows on a wide phone. */
private val NAV_ITEM_MAX_WIDTH = 156.dp
private const val PRESSED_WASH = 0.16f

@Preview
@Composable
fun prevBNB() {
    TasselTheme(darkTheme = false) {
        BottomNavButton(ToggleButtonState.RECENTS, onRecents = {}, onFolders = {})
    }
}

package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * A flat row inside the gutter with an ink rule under it: a headline, an optional supporting line
 * and an optional leading icon. With [onClick] the whole row is one 48 dp button. [ground] is the
 * plane the row sits on: the screen's ground, or surface-raised inside a sheet or the drawer, so a
 * row is never a band of another tone.
 */
@Composable
fun TasselListItem(
    headline: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    ground: Color = tasselColors().ground
) {
    val colors = tasselColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    Column(modifier.padding(horizontal = DesignTokens.Space.gutter).fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier
                            .focusOutline()
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button,
                                onClick = onClick
                            )
                    } else {
                        Modifier.semantics(mergeDescendants = true) { }
                    }
                )
                .background(if (pressed || hovered) colors.surfaceSunken else ground)
                .heightIn(min = DesignTokens.Size.sizeControl)
                .padding(vertical = DesignTokens.Space.space3),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.text,
                    modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(text = headline, color = colors.text, fontSize = DesignTokens.Type.textMd)
                if (supporting != null) {
                    Text(
                        text = supporting,
                        color = colors.textSecondary,
                        fontSize = DesignTokens.Type.textSm
                    )
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(
                DesignTokens.Radius.hairlineWidth
            ).background(colors.hairline)
        )
    }
}

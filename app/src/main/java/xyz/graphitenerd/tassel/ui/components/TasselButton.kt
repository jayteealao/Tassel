package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import xyz.graphitenerd.tassel.ui.theme.ClearColor
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

enum class ButtonTone {
    /** Solid ink with the hard offset shadow: the one primary action of a surface. */
    Filled,

    /** An ink border with the same offset shadow: a secondary action beside the primary one. */
    Outlined,

    /** An underlined label with no fill: a quiet action such as Cancel or Try again. */
    Text
}

/**
 * Tassel's button. At least 48 dp tall, its label wraps at large font sizes rather than being cut.
 * Pressing it settles the offset shadow; disabled, it turns flat and sunken.
 */
@Composable
fun TasselButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: ButtonTone = ButtonTone.Filled,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = tasselColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)

    val raised = enabled && tone != ButtonTone.Text
    val fill = when {
        !enabled && tone != ButtonTone.Text -> colors.surfaceSunken
        tone == ButtonTone.Filled -> colors.accent
        tone == ButtonTone.Outlined -> colors.surface
        else -> ClearColor
    }
    val edge = when {
        !enabled && tone != ButtonTone.Text -> colors.surfaceSunken
        tone == ButtonTone.Filled -> colors.accent
        tone == ButtonTone.Outlined -> colors.border
        else -> ClearColor
    }
    val content = when {
        !enabled -> colors.textSecondary
        tone == ButtonTone.Filled -> colors.textOnAccent
        else -> colors.text
    }
    // Pressed and hovered states darken the fill with a wash of the label colour over it.
    val wash = when {
        !enabled -> ClearColor
        tone == ButtonTone.Text && (pressed || hovered) -> colors.accentSoft
        pressed -> content.copy(alpha = PRESSED_WASH)
        hovered -> content.copy(alpha = HOVER_WASH)
        else -> ClearColor
    }
    val shadowOffset = if (pressed) SHADOW_PRESSED else SHADOW_RAISED
    val shadowColor = colors.shadow
    val radius = DesignTokens.Radius.radiusSm

    Row(
        modifier = modifier
            .then(
                if (raised) {
                    Modifier.drawBehind {
                        val offset = shadowOffset.toPx()
                        drawRoundRect(
                            color = shadowColor,
                            topLeft = Offset(offset, offset),
                            size = size,
                            cornerRadius = CornerRadius(radius.toPx())
                        )
                    }
                } else {
                    Modifier
                }
            )
            .focusOutline(shape)
            .clip(shape)
            .background(fill)
            .background(wash)
            .border(DesignTokens.Radius.borderWidth, edge, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .defaultMinSize(
                minWidth = DesignTokens.Size.sizeTarget,
                minHeight = DesignTokens.Size.sizeControl
            )
            .padding(
                horizontal = if (tone ==
                    ButtonTone.Text
                ) {
                    DesignTokens.Space.space3
                } else {
                    DesignTokens.Space.space5
                },
                vertical = DesignTokens.Space.space2
            ),
        horizontalArrangement = Arrangement.spacedBy(
            DesignTokens.Space.space2,
            Alignment.CenterHorizontally
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(DesignTokens.Size.sizeIcon)
            )
        }
        Text(
            text = text,
            color = content,
            fontSize = DesignTokens.Type.textMd,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            textDecoration = if (tone == ButtonTone.Text) TextDecoration.Underline else null
        )
    }
}

private val SHADOW_RAISED = 3.dp
private val SHADOW_PRESSED = 1.dp
private const val PRESSED_WASH = 0.16f
private const val HOVER_WASH = 0.08f

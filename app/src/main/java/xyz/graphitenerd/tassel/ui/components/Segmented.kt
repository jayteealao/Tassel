package xyz.graphitenerd.tassel.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * A choice of one option out of a few, drawn as joined segments in an ink outline. The chosen
 * segment is filled with ink. Each segment is a radio button of one group, at least 48 dp tall, and
 * a label that does not fit wraps rather than being cut, so the control grows with the font scale.
 *
 * ```
 * TasselSegmented(
 *     options = ThemeChoice.entries,
 *     selected = choice,
 *     label = { it.label },
 *     onSelect = onChoose,
 *     contentDescription = "Appearance"
 * )
 * ```
 */
@Composable
fun <T> TasselSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .border(DesignTokens.Radius.borderWidth, colors.border, shape)
            .selectableGroup()
            .semantics { this.contentDescription = contentDescription }
    ) {
        options.forEachIndexed { index, option ->
            if (index > 0) {
                Box(
                    Modifier
                        .width(DesignTokens.Radius.hairlineWidth)
                        .fillMaxHeight()
                        .background(colors.border)
                )
            }
            Segment(
                text = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun Segment(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = tasselColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    // The fill changes over the fast duration; the platform's "Remove animations" setting scales it
    // to nothing, since Compose follows the animator duration scale.
    val fill by animateColorAsState(
        targetValue = when {
            selected -> colors.accent
            pressed || hovered -> colors.surfaceSunken
            else -> colors.surface
        },
        animationSpec = tween(DesignTokens.Motion.durationFast),
        label = "segment fill"
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .focusOutline()
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .background(fill)
            .heightIn(min = DesignTokens.Size.sizeTarget)
            .padding(
                horizontal = DesignTokens.Space.space2,
                vertical = DesignTokens.Space.space2
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) colors.textOnAccent else colors.text,
            fontSize = DesignTokens.Type.textMd,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            textAlign = TextAlign.Center
        )
    }
}

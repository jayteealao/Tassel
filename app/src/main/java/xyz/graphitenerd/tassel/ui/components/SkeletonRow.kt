package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * The shape of a bookmark row while the list loads: a sunken tile and two sunken bars in the row's
 * rhythm. It is silent to screen readers; give the list around it a "Loading" description.
 */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier) {
    val colors = tasselColors()
    val bar = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    Row(
        modifier = modifier
            .clearAndSetSemantics { }
            .fillMaxWidth()
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(vertical = DesignTokens.Space.space3),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(DesignTokens.Size.sizeTarget)
                .clip(bar)
                .background(colors.surfaceSunken)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(LONG_BAR)
                    .height(DesignTokens.Space.space3)
                    .clip(bar)
                    .background(colors.surfaceSunken)
            )
            Box(
                Modifier
                    .fillMaxWidth(SHORT_BAR)
                    .height(DesignTokens.Space.space3)
                    .clip(bar)
                    .background(colors.surfaceSunken)
            )
        }
    }
}

/** The minimum height of a bookmark row, which the skeleton keeps so nothing jumps on load. */
private val ROW_MIN_HEIGHT = 72.dp
private const val LONG_BAR = 0.8f
private const val SHORT_BAR = 0.4f

package xyz.graphitenerd.tassel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** The round tick at the start of a row; it fades and grows in while the list is in selection mode. */
@Composable
fun SelectionCheckbox(visible: Boolean, isSelected: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(DesignTokens.Motion.durationFast)) +
            scaleIn(tween(DesignTokens.Motion.durationFast)),
        exit = fadeOut(tween(DesignTokens.Motion.durationFast)) +
            scaleOut(tween(DesignTokens.Motion.durationFast))
    ) {
        Tick(isSelected)
    }
}

@Composable
private fun Tick(isSelected: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .then(
                if (isSelected) {
                    Modifier
                        .background(tasselColors().accent, CircleShape)
                } else {
                    Modifier
                        .border(2.dp, tasselColors().border, CircleShape)
                        .background(tasselColors().surface, CircleShape)
                }
            ),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.Check,
                // The row carries the selected state, so the mark itself is not read.
                contentDescription = null,
                tint = tasselColors().textOnAccent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

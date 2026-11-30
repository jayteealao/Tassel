package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/** How far a row must be dragged, as a share of its width, before letting go edits or deletes it. */
const val SWIPE_COMMIT_FRACTION = 0.75f

/** The drag distance that commits a swipe on a row [totalDistance] wide: 75 % of it. */
internal fun swipeThreshold(totalDistance: Float): Float = totalDistance * SWIPE_COMMIT_FRACTION

/**
 * A list row that can be swiped. Dragged start-to-end past 75 % of its width it calls [onEdit]
 * behind an ink "Edit" reveal; dragged end-to-start it calls [onDelete] behind a red "Delete"
 * reveal. A shorter drag snaps back and does nothing. Directions follow the layout direction, so
 * they mirror in right-to-left languages. With [enabled] false, for example in selection mode, the
 * row does not move. The action runs once the row has settled, then the row snaps back in place for
 * the list to keep or remove it.
 */
@Composable
fun SwipeBox(
    modifier: Modifier = Modifier,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val state = rememberSwipeToDismissBoxState(positionalThreshold = ::swipeThreshold)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        gesturesEnabled = enabled,
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDelete()
                }

                SwipeToDismissBoxValue.StartToEnd -> onEdit()

                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { state.snapTo(SwipeToDismissBoxValue.Settled) }
        },
        backgroundContent = {
            when (state.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> SwipeReveal(SwipeAction.Edit)
                SwipeToDismissBoxValue.EndToStart -> SwipeReveal(SwipeAction.Delete)
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
        content = content
    )
}

/**
 * The Edit and Delete actions of a row for TalkBack and other accessibility services, the same two
 * actions the swipe gives. Put them on the row's spoken node.
 */
fun rowSwipeActions(onEdit: () -> Unit, onDelete: () -> Unit): List<CustomAccessibilityAction> =
    listOf(
        CustomAccessibilityAction("Edit") {
            onEdit()
            true
        },
        CustomAccessibilityAction("Delete") {
            onDelete()
            true
        }
    )

private enum class SwipeAction { Edit, Delete }

/** What shows under a row while it is dragged: the action's word and icon on its colour. */
@Composable
private fun SwipeReveal(action: SwipeAction) {
    val colors = tasselColors()
    val ground: Color
    val ink: Color
    val label: String
    val icon: ImageVector
    when (action) {
        SwipeAction.Edit -> {
            ground = colors.accent
            ink = colors.textOnAccent
            label = "Edit"
            icon = Icons.Outlined.Edit
        }

        SwipeAction.Delete -> {
            ground = colors.error
            ink = colors.surface
            label = "Delete"
            icon = Icons.Outlined.Delete
        }
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(ground)
            .padding(horizontal = DesignTokens.Space.space5),
        horizontalArrangement = Arrangement.spacedBy(
            DesignTokens.Space.space2,
            if (action == SwipeAction.Edit) Alignment.Start else Alignment.End
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (action == SwipeAction.Edit) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(DesignTokens.Size.sizeIcon))
        }
        Text(
            text = label,
            color = ink,
            fontSize = DesignTokens.Type.textSm,
            fontWeight = FontWeight.Medium
        )
        if (action == SwipeAction.Delete) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(DesignTokens.Size.sizeIcon))
        }
    }
}

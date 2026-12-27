package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.sign
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** How far a row must be dragged, as a share of its width, before letting go edits or deletes it. */
private const val SWIPE_COMMIT_FRACTION = 0.75f

/** The speed, a second, from which Compose takes a release as a fling and lets it set the direction. */
private val FlingVelocity = 125.dp

/**
 * A list row that can be swiped. Dragged start-to-end past 75 % of its width it calls [onEdit]
 * behind an ink "Edit" reveal; dragged end-to-start it calls [onDelete] behind a red "Delete"
 * reveal. A shorter drag snaps back and does nothing, however fast it is and also when the finger
 * rests before it lifts; so does a longer one that is flung back. Directions follow the layout
 * direction, so they mirror in right-to-left languages. With [enabled] false, for example in
 * selection mode, the row does not move. The action runs once the row has settled, then the row
 * snaps back in place for the list to keep or remove it.
 *
 * It is no SwipeToDismissBox of Material, because that takes no fling behaviour of the app and
 * always lets a resting row go to its nearest end.
 */
@Composable
fun SwipeBox(
    modifier: Modifier = Modifier,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    // Not saved: a row that is rebuilt while it is dragged starts in its place again.
    val state = remember { AnchoredDraggableState<SwipeEnd>(SwipeEnd.Rest) }
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentOnEdit by rememberUpdatedState(onEdit)
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(state.settledValue) {
        when (state.settledValue) {
            SwipeEnd.Rest -> return@LaunchedEffect

            SwipeEnd.Edit -> currentOnEdit()

            SwipeEnd.Delete -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnDelete()
            }
        }
        state.snapTo(SwipeEnd.Rest)
    }
    Box(
        modifier = modifier.anchoredDraggable(
            state = state,
            orientation = Orientation.Horizontal,
            enabled = enabled && state.settledValue == SwipeEnd.Rest,
            flingBehavior = rememberSwipeRelease(state)
        ),
        propagateMinConstraints = true
    ) {
        Box(Modifier.matchParentSize()) {
            val side by remember { derivedStateOf { state.dragOffset.sign } }
            if (side > 0f) SwipeReveal(SwipeAction.Edit)
            if (side < 0f) SwipeReveal(SwipeAction.Delete)
        }
        Row(
            modifier = Modifier
                .onSizeChanged { size ->
                    val width = size.width.toFloat()
                    state.updateAnchors(
                        DraggableAnchors {
                            SwipeEnd.Delete at -width
                            SwipeEnd.Rest at 0f
                            SwipeEnd.Edit at width
                        },
                        newTarget = state.settledValue
                    )
                }
                .offset { IntOffset(state.dragOffset.roundToInt(), 0) },
            content = content
        )
    }
}

/** Where a row can come to rest: in its place, or swiped out to one side. */
private enum class SwipeEnd { Rest, Edit, Delete }

/** How far the row stands from its place, start to end; 0 until it has been measured. */
private val AnchoredDraggableState<SwipeEnd>.dragOffset: Float
    get() = if (offset.isNaN()) 0f else offset

/**
 * Decides where a row goes when the finger lifts. Compose measures the 75 % from the end that the
 * finger moves away from, and does not measure at all for a finger at rest or for a fling. So each
 * release is passed on as a slow move away from the row's place, and the 75 % always count from
 * there. Only a fling back towards that place keeps its speed, and takes the row there.
 */
@Composable
private fun rememberSwipeRelease(state: AnchoredDraggableState<SwipeEnd>): FlingBehavior {
    val settle = AnchoredDraggableDefaults.flingBehavior(
        state = state,
        positionalThreshold = { width -> width * SWIPE_COMMIT_FRACTION }
    )
    val flingVelocity = with(LocalDensity.current) { FlingVelocity.toPx() }
    return remember(state, settle, flingVelocity) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val away = state.dragOffset.sign
                val flungBack = initialVelocity * away <= -flingVelocity
                val velocity = if (flungBack) initialVelocity else away
                return with(settle) { performFling(velocity) }
            }
        }
    }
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

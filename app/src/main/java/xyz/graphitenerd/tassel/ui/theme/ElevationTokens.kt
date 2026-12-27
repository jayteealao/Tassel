package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The colour of the hard offset shadow under raised controls (the bottom bar buttons and the
 * primary button). The values are the shadow-raised row of the Elevation table in DESIGN.md; the
 * generated [DesignTokens] has no shadow role yet, so they live here, by hand, until it does.
 */
object ElevationTokens {
    val shadowRaisedLight = Color(0xFF141414)
    val shadowRaisedDark = Color(0xFF4A4A45)

    /** How far the shadow-raised offset falls, right and down. */
    val shadowRaisedOffset = 3.dp

    /** How far the offset falls while a raised control is pressed: it sinks toward the ground. */
    val shadowPressedOffset = 1.dp
}

/**
 * The hard offset shadow of a raised control or card whose corners have [radius]; it sinks while
 * [pressed]. It goes before a clip in the chain, which would cut it off.
 */
@Composable
fun Modifier.hardShadow(radius: Dp, pressed: Boolean = false): Modifier {
    val color = tasselColors().shadow
    val fall = if (pressed) ElevationTokens.shadowPressedOffset else ElevationTokens.shadowRaisedOffset
    return drawBehind {
        val offset = fall.toPx()
        drawRoundRect(color, Offset(offset, offset), size, CornerRadius(radius.toPx()))
    }
}

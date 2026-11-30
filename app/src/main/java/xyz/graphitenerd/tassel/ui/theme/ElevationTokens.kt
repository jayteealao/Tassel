package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The colour of the hard offset shadow under raised controls (the bottom bar buttons and the
 * primary button). The values are the shadow-raised row of the Elevation table in DESIGN.md; the
 * generated [DesignTokens] has no shadow role yet, so they live here, by hand, until it does.
 */
object ElevationTokens {
    val shadowRaisedLight = Color(0xFF141414)
    val shadowRaisedDark = Color(0xFF4A4A45)
}

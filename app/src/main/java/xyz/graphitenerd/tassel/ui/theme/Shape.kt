package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Shapes as M2Shapes
import androidx.compose.material3.Shapes as M3Shapes

private val small = RoundedCornerShape(DesignTokens.Radius.radiusSm)
private val medium = RoundedCornerShape(DesignTokens.Radius.radiusMd)
private val large = RoundedCornerShape(DesignTokens.Radius.radiusLg)

/** radius-sm for buttons, fields and tiles; radius-lg for sheets and other large surfaces. */
val TasselShapes = M3Shapes(
    extraSmall = small,
    small = small,
    medium = medium,
    large = large,
    extraLarge = large
)

/** The same shapes for the screens that still draw with Material 2 components. */
val TasselM2Shapes = M2Shapes(
    small = small,
    medium = medium,
    large = large
)

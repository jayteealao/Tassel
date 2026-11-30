package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.material.Typography as M2Typography
import androidx.compose.material3.Typography as M3Typography

// The fixed Operate scale of DESIGN.md: Roboto at 12 / 14 / 16 / 19 / 23 sp, in sp so that it
// follows the font scale. Titles lead at 1.25, body and labels at 1.45.
private const val TITLE_LEADING = 1.25f
private const val BODY_LEADING = 1.45f

private fun style(size: TextUnit, weight: FontWeight, leading: Float) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size,
    lineHeight = (size.value * leading).sp
)

private fun title(size: TextUnit, weight: FontWeight) = style(size, weight, TITLE_LEADING)
private fun body(size: TextUnit, weight: FontWeight = FontWeight.Normal) =
    style(size, weight, BODY_LEADING)

private val xs = DesignTokens.Type.textXs
private val sm = DesignTokens.Type.textSm
private val md = DesignTokens.Type.textMd
private val lg = DesignTokens.Type.textLg
private val xl = DesignTokens.Type.textXl

val TasselTypography = M3Typography(
    displayLarge = title(xl, FontWeight.Black),
    displayMedium = title(xl, FontWeight.Black),
    displaySmall = title(xl, FontWeight.Black),
    headlineLarge = title(xl, FontWeight.Bold),
    headlineMedium = title(xl, FontWeight.Bold),
    headlineSmall = title(xl, FontWeight.Bold),
    titleLarge = title(xl, FontWeight.Bold),
    titleMedium = title(lg, FontWeight.Bold),
    titleSmall = title(md, FontWeight.Medium),
    bodyLarge = body(md),
    bodyMedium = body(sm),
    bodySmall = body(xs),
    labelLarge = body(sm, FontWeight.Medium),
    labelMedium = body(xs, FontWeight.Medium),
    labelSmall = body(xs, FontWeight.Medium)
)

/** The same scale for the screens that still draw with Material 2 components. */
val TasselM2Typography = M2Typography(
    h1 = title(xl, FontWeight.Black),
    h2 = title(xl, FontWeight.Black),
    h3 = title(xl, FontWeight.Bold),
    h4 = title(xl, FontWeight.Bold),
    h5 = title(xl, FontWeight.Bold),
    h6 = title(lg, FontWeight.Bold),
    subtitle1 = title(md, FontWeight.Medium),
    subtitle2 = title(sm, FontWeight.Medium),
    body1 = body(md),
    body2 = body(sm),
    button = body(sm, FontWeight.Medium),
    caption = body(xs),
    overline = body(xs, FontWeight.Medium)
)

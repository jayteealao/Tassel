package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// The fixed Operate scale of DESIGN.md: Roboto at 12 / 14 / 16 / 19 / 23 sp, in sp so that it
// follows the font scale. Titles lead at 1.25, body and labels at 1.45.
internal const val TITLE_LEADING = 1.25f
internal const val BODY_LEADING = 1.45f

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

val TasselTypography = Typography(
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


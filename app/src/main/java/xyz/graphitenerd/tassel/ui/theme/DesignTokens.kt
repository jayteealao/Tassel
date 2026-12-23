// Generated from the token tables of DESIGN.md. wf.mjs design tokens writes this file; do not edit it.
package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object DesignTokens {
    object ColorsLight {
        val ground = Color(0xFFFFFFFF)
        val surface = Color(0xFFFFFFFF)
        val surfaceRaised = Color(0xFFFFFFFF)
        val surfaceSunken = Color(0xFFF2F2F0)
        val text = Color(0xFF141414)
        val textSecondary = Color(0xFF5E5E5A)
        val textOnAccent = Color(0xFFFFFFFF)
        val accent = Color(0xFF141414)
        val accentSoft = Color(0xFFF2F2F0)
        val border = Color(0xFF141414)
        val hairline = Color(0xFF141414)
        val focus = Color(0xFF141414)
        val error = Color(0xFFB3261E)
        val warning = Color(0xFF8A5300)
        val success = Color(0xFF2E6B34)
        val info = Color(0xFF0B6385)
        val scrim = Color(0x66141414)
    }
    object ColorsDark {
        val ground = Color(0xFF161615)
        val surface = Color(0xFF161615)
        val surfaceRaised = Color(0xFF222220)
        val surfaceSunken = Color(0xFF262624)
        val text = Color(0xFFECECE7)
        val textSecondary = Color(0xFFA9A9A2)
        val textOnAccent = Color(0xFF161615)
        val accent = Color(0xFFECECE7)
        val accentSoft = Color(0xFF2C2C29)
        val border = Color(0xFF8C8C85)
        val hairline = Color(0xFF4E4E49)
        val focus = Color(0xFFECECE7)
        val error = Color(0xFFFF8A80)
        val warning = Color(0xFFF2C14E)
        val success = Color(0xFF86CF8F)
        val info = Color(0xFF7CC4E4)
        val scrim = Color(0x99000000)
    }
    object Space {
        val space1 = 4.dp
        val space2 = 8.dp
        val space3 = 12.dp
        val space4 = 16.dp
        val space5 = 24.dp
        val space6 = 32.dp
        val gutter = 20.dp
    }
    object Size {
        val sizeTarget = 48.dp
        val sizeControl = 48.dp
        val sizeIcon = 24.dp
        val sizeFavicon = 20.dp
        // measure: 70ch
    }
    object Radius {
        val radiusSm = 8.dp
        val radiusMd = 8.dp
        val radiusLg = 16.dp
        val radiusFull = 999.dp
        val borderWidth = 2.dp
        val hairlineWidth = 1.dp
    }
    object Type {
        val textXs = 12.sp
        val textSm = 14.sp
        val textMd = 16.sp
        val textLg = 19.sp
        val textXl = 23.sp
    }
    object Motion {
        const val durationFast = 100
        const val durationBase = 250
        const val durationSlow = 400
        // ease-standard: cubic-bezier(0.2, 0, 0, 1)
        // ease-exit: cubic-bezier(0.3, 0, 1, 1)
    }
    object Fonts {
        const val fontBody = "Roboto, system-ui, sans-serif"
        const val fontDisplay = "Roboto, system-ui, sans-serif"
        const val fontMono = "monospace"
    }
}

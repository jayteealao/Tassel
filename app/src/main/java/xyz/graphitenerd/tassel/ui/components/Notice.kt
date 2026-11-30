package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

enum class NoticeTone { Info, Error }

/**
 * A short message in the flow of a screen: what happened and what to do next. Colour sits only on
 * its edge and icon. Screen readers announce it when it appears; an error interrupts.
 */
@Composable
fun Notice(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    tone: NoticeTone = NoticeTone.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = tasselColors()
    // Red is the one hue of the system and marks errors only; every other notice is ink.
    val toneColor = if (tone == NoticeTone.Error) colors.error else colors.text
    Column(
        modifier = modifier
            .padding(horizontal = DesignTokens.Space.gutter)
            .fillMaxWidth()
            .background(colors.surface)
    ) {
        Box(
            Modifier.fillMaxWidth().height(
                DesignTokens.Radius.hairlineWidth
            ).background(colors.hairline)
        )
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // The tone edge stays a hairline: a thicker coloured stripe reads as decoration.
            Box(
                Modifier.width(
                    DesignTokens.Radius.hairlineWidth
                ).fillMaxHeight().background(toneColor)
            )
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(
                        horizontal = DesignTokens.Space.space4,
                        vertical = DesignTokens.Space.space3
                    ),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = if (tone ==
                            NoticeTone.Error
                        ) {
                            Icons.Outlined.ErrorOutline
                        } else {
                            Icons.Outlined.Info
                        },
                        contentDescription = null,
                        tint = toneColor,
                        modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {
                                liveRegion = if (tone == NoticeTone.Error) {
                                    LiveRegionMode.Assertive
                                } else {
                                    LiveRegionMode.Polite
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space1)
                    ) {
                        Text(
                            text = title,
                            color = colors.text,
                            fontSize = DesignTokens.Type.textSm,
                            fontWeight = FontWeight.Bold
                        )
                        if (body != null) {
                            Text(
                                text = body,
                                color = colors.textSecondary,
                                fontSize = DesignTokens.Type.textSm
                            )
                        }
                    }
                }
                if (actionLabel != null && onAction != null) {
                    TasselButton(
                        text = actionLabel,
                        onClick = onAction,
                        tone = ButtonTone.Text,
                        modifier = Modifier.padding(
                            start = DesignTokens.Space.space6 + DesignTokens.Space.space3,
                            bottom = DesignTokens.Space.space2
                        )
                    )
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(
                DesignTokens.Radius.hairlineWidth
            ).background(colors.hairline)
        )
    }
}

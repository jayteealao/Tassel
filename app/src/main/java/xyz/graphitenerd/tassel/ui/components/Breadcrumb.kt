package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/**
 * The path to the folder on show, as "Home / Programming / Rust". Each earlier crumb is a 48 dp
 * target that goes back to it; the last crumb is the current location. The row scrolls sideways
 * and keeps the current location in view. With [onPickCurrent], the current location is a radio
 * target too, so the folder on show can itself be picked; [currentPicked] marks it picked.
 */
@Composable
fun Breadcrumb(
    crumbs: List<FolderCrumb>,
    onCrumb: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onPickCurrent: (() -> Unit)? = null,
    currentPicked: Boolean = false
) {
    val colors = tasselColors()
    val scroll = rememberScrollState()
    LaunchedEffect(crumbs) { scroll.scrollTo(scroll.maxValue) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = DesignTokens.Space.gutter - DesignTokens.Space.space1),
        verticalAlignment = Alignment.CenterVertically
    ) {
        crumbs.forEachIndexed { index, crumb ->
            if (index > 0) {
                Text(
                    text = "/",
                    color = colors.textSecondary,
                    fontSize = DesignTokens.Type.textSm,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
            val current = index == crumbs.lastIndex
            val target = Modifier.defaultMinSize(
                minWidth = DesignTokens.Size.sizeTarget,
                minHeight = DesignTokens.Size.sizeTarget
            )
            Box(
                modifier = if (current && onPickCurrent != null) {
                    target
                        .focusOutline()
                        .then(
                            if (currentPicked) Modifier.background(colors.accentSoft) else Modifier
                        )
                        .selectable(
                            selected = currentPicked,
                            role = Role.RadioButton,
                            onClick = onPickCurrent
                        )
                        .semantics { stateDescription = CURRENT_LOCATION }
                } else if (current) {
                    target.semantics { stateDescription = CURRENT_LOCATION }
                } else {
                    target
                        .focusOutline()
                        .clickable(role = Role.Button) { onCrumb(crumb.id) }
                }.padding(horizontal = DesignTokens.Space.space1),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = crumb.label,
                    color = if (current) colors.text else colors.textSecondary,
                    fontSize = DesignTokens.Type.textSm,
                    fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

private const val CURRENT_LOCATION = "Current location"

package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.ui.components.focusOutline
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/**
 * A smart collection as an outlined chip: icon, name and count. It is at least 48 dp tall and
 * grows with the text at large font sizes.
 */
@Composable
fun CompactSmartCollectionCard(
    collectionWithCount: SmartCollectionWithCount,
    onClick: (SmartCollection) -> Unit,
    modifier: Modifier = Modifier
) {
    val collection = collectionWithCount.collection
    val count = collectionWithCount.count
    val colors = tasselColors()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusFull)

    Row(
        modifier = modifier
            .focusOutline(shape)
            .clip(shape)
            .background(colors.surface)
            .border(DesignTokens.Radius.hairlineWidth, colors.border, shape)
            .clickable(role = Role.Button) { onClick(collection) }
            .heightIn(min = DesignTokens.Size.sizeTarget)
            .padding(horizontal = DesignTokens.Space.space4, vertical = DesignTokens.Space.space2),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = collection.icon,
            contentDescription = null,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon),
            tint = colors.text
        )
        Text(
            text = collection.title,
            fontSize = DesignTokens.Type.textMd,
            fontWeight = FontWeight.Medium,
            color = colors.text
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                fontSize = DesignTokens.Type.textSm,
                color = colors.textSecondary
            )
        }
    }
}

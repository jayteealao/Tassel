package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/**
 * The smart collections as a row of chips that scrolls sideways with no scroll bar. Shows nothing
 * when there are no collections.
 */
@Composable
fun SmartCollectionsSection(
    collections: List<SmartCollectionWithCount>,
    onCollectionClick: (SmartCollection) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues()
) {
    if (collections.isEmpty()) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2)
    ) {
        items(collections, key = { it.collection.id }) { collectionWithCount ->
            CompactSmartCollectionCard(
                collectionWithCount = collectionWithCount,
                onClick = onCollectionClick
            )
        }
    }
}

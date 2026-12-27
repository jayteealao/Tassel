package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** The heading of a part of a screen, such as "Preview" or "Bookmarks in Home · 564". */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = tasselColors().text,
        fontSize = DesignTokens.Type.textMd,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .semantics { heading() }
            .padding(top = DesignTokens.Space.space5, bottom = DesignTokens.Space.space2)
    )
}

package xyz.graphitenerd.tassel.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/** The metadata key under which a folder entry carries its folder id, so the panes can find it. */
const val FOLDER_ID_METADATA = "tassel.folderId"

/** Which part of a wide window a folder entry draws. */
sealed interface FolderPane {
    /** The whole screen, as on a phone. */
    data object Single : FolderPane

    /** The folder list beside the detail: this level's folders, with [openFolderId] marked open. */
    data class List(val openFolderId: Long) : FolderPane

    /** The open folder's whole content, beside the list. */
    data object Detail : FolderPane

    /** Home alone on a wide window: its folders and its own bookmarks side by side, from one entry. */
    data object Both : FolderPane
}

/** The pane a folder entry is drawn in; one pane, the whole screen, unless the panes say otherwise. */
val LocalFolderPane = staticCompositionLocalOf<FolderPane> { FolderPane.Single }

/** What the folder list pane draws at its foot: the bottom bar, when that is the navigation. */
val LocalPaneFooter = staticCompositionLocalOf<@Composable () -> Unit> { {} }

/** Two equal panes with a hairline between them: the folder [list] at the start, the [detail] at the end. */
@Composable
fun FolderPanesLayout(
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight()) { list() }
        VerticalDivider(
            thickness = DesignTokens.Radius.hairlineWidth,
            color = tasselColors().hairline
        )
        Box(Modifier.weight(1f).fillMaxHeight()) { detail() }
    }
}

/**
 * Shows folder levels as two panes on a wide window: the two newest folder levels of the back stack
 * are the list and the detail; Home alone draws both halves from its one entry. Any other entry on
 * top falls back to one full pane. Each entry is drawn once per scene, since one entry drawn twice
 * would share its saved state.
 *
 * [footer] is drawn at the foot of the list pane: the bottom bar when it is the navigation, else
 * nothing.
 */
class FolderPaneSceneStrategy(private val footer: @Composable () -> Unit) : SceneStrategy<NavKey> {

    override fun SceneStrategyScope<NavKey>.calculateScene(
        entries: kotlin.collections.List<NavEntry<NavKey>>
    ): Scene<NavKey>? {
        val detail = entries.lastOrNull() ?: return null
        val detailId = detail.folderId() ?: return null
        val list = entries.getOrNull(entries.lastIndex - 1)
        return if (list?.folderId() != null) {
            FolderPanesScene(list, detail, detailId, entries.dropLast(1), footer)
        } else {
            FolderRootScene(detail, entries.dropLast(1), footer)
        }
    }
}

private fun NavEntry<NavKey>.folderId(): Long? = metadata[FOLDER_ID_METADATA] as? Long

/** The folder list and the open folder side by side. One key for every pair, so the detail swaps in place. */
private class FolderPanesScene(
    private val list: NavEntry<NavKey>,
    private val detail: NavEntry<NavKey>,
    private val openFolderId: Long,
    override val previousEntries: kotlin.collections.List<NavEntry<NavKey>>,
    private val footer: @Composable () -> Unit
) : Scene<NavKey> {
    override val key: Any = "folder-panes"
    override val entries: kotlin.collections.List<NavEntry<NavKey>> = listOf(list, detail)
    override val content: @Composable () -> Unit = {
        FolderPanesLayout(
            list = {
                CompositionLocalProvider(
                    LocalFolderPane provides FolderPane.List(openFolderId),
                    LocalPaneFooter provides footer
                ) { list.Content() }
            },
            detail = {
                CompositionLocalProvider(LocalFolderPane provides FolderPane.Detail) {
                    detail.Content()
                }
            }
        )
    }
}

/** Home alone on a wide window: its one entry draws the list and the detail. */
private class FolderRootScene(
    private val entry: NavEntry<NavKey>,
    override val previousEntries: kotlin.collections.List<NavEntry<NavKey>>,
    private val footer: @Composable () -> Unit
) : Scene<NavKey> {
    override val key: Any = "folder-root"
    override val entries: kotlin.collections.List<NavEntry<NavKey>> = listOf(entry)
    override val content: @Composable () -> Unit = {
        CompositionLocalProvider(
            LocalFolderPane provides FolderPane.Both,
            LocalPaneFooter provides footer
        ) { entry.Content() }
    }
}

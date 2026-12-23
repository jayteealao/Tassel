package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.navigation.FOLDER_ID_METADATA
import xyz.graphitenerd.tassel.navigation.FolderPane
import xyz.graphitenerd.tassel.navigation.FolderPaneSceneStrategy
import xyz.graphitenerd.tassel.navigation.LocalFolderPane
import xyz.graphitenerd.tassel.navigation.TasselRoute

/** Wide windows show the two newest folder levels side by side; compact windows show one pane. */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class FolderPanesTest {

    @get:Rule
    val compose = createComposeRule()

    private val strategy = FolderPaneSceneStrategy(footer = {})

    private fun entry(key: NavKey): NavEntry<NavKey> = NavEntry(
        key = key,
        contentKey = key.toString(),
        metadata = if (key is TasselRoute.Folders) {
            mapOf(FOLDER_ID_METADATA to key.folderId)
        } else {
            emptyMap()
        },
        content = {}
    )

    private fun scene(vararg keys: NavKey): Scene<NavKey>? = with(strategy) {
        SceneStrategyScope<NavKey>().calculateScene(keys.map(::entry))
    }

    @Test
    fun a_stack_without_a_folder_on_top_falls_back_to_one_pane() {
        assertNull(scene(TasselRoute.Recents))
        assertNull(
            scene(TasselRoute.Recents, TasselRoute.Folders(1), TasselRoute.Folders(9), TasselRoute.Settings)
        )
    }

    @Test
    fun home_alone_is_one_entry_that_draws_both_halves() {
        val scene = scene(TasselRoute.Recents, TasselRoute.Folders(1))!!
        assertEquals(listOf("Folders(folderId=1)"), scene.entries.map { it.contentKey })
        assertEquals(listOf("Recents"), scene.previousEntries.map { it.contentKey })
    }

    @Test
    fun the_two_newest_folder_levels_are_the_list_and_the_detail() {
        val scene = scene(
            TasselRoute.Recents,
            TasselRoute.Folders(1),
            TasselRoute.Folders(5),
            TasselRoute.Folders(9)
        )!!
        assertEquals(
            listOf("Folders(folderId=5)", "Folders(folderId=9)"),
            scene.entries.map { it.contentKey }
        )
        assertEquals("Folders(folderId=5)", scene.previousEntries.last().contentKey)
    }

    @Test
    fun the_display_shows_two_panes_when_wide_and_one_when_compact() {
        val backStack = NavBackStack<NavKey>(
            TasselRoute.Recents,
            TasselRoute.Folders(1),
            TasselRoute.Folders(5),
            TasselRoute.Folders(9)
        )
        var wide by mutableStateOf(true)
        compose.setContent {
            NavDisplay(
                backStack = backStack,
                sceneStrategies = if (wide) listOf(strategy) else emptyList(),
                entryProvider = entryProvider {
                    entry<TasselRoute.Recents> { Text("Recents") }
                    entry<TasselRoute.Folders>(
                        metadata = { mapOf(FOLDER_ID_METADATA to it.folderId) }
                    ) { key ->
                        Text("${paneName(LocalFolderPane.current)} ${key.folderId}")
                    }
                }
            )
        }

        compose.onNodeWithText("list 5").assertIsDisplayed()
        compose.onNodeWithText("detail 9").assertIsDisplayed()

        wide = false
        compose.waitForIdle()
        compose.onNodeWithText("single 9").assertIsDisplayed()
        compose.onNodeWithText("list 5").assertDoesNotExist()
        compose.onNodeWithText("detail 9").assertDoesNotExist()

        wide = true
        compose.waitForIdle()
        compose.onNodeWithText("list 5").assertIsDisplayed()
        compose.onNodeWithText("detail 9").assertIsDisplayed()
    }

    private fun paneName(pane: FolderPane): String = when (pane) {
        FolderPane.Single -> "single"
        is FolderPane.List -> "list"
        FolderPane.Detail -> "detail"
        FolderPane.Both -> "both"
    }
}

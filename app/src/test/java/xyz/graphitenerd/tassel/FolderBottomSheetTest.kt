package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.ui.FolderSheetContent
import xyz.graphitenerd.tassel.ui.foldersheet.CreateForm
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.FolderRowUi
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState

@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class FolderBottomSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val home = FolderCrumb(1, "Home")
    private val programming = FolderCrumb(4, "Programming")

    private val rows = listOf(
        FolderRowUi(
            id = 7,
            label = "Kotlin",
            untitled = false,
            countLine = "Empty",
            hasSubfolders = false
        ),
        FolderRowUi(
            id = 8,
            label = "Rust",
            untitled = false,
            countLine = "2 bookmarks · 1 folder",
            hasSubfolders = true
        ),
        FolderRowUi(
            id = 9,
            label = FolderSheetCopy.UNTITLED,
            untitled = true,
            countLine = "Empty",
            hasSubfolders = false
        )
    )

    private fun browse(mode: FolderSheetMode, pickedId: Long? = null) = FolderSheetUiState(
        visible = true,
        mode = mode,
        folderId = 4,
        path = listOf(home, programming),
        rows = rows,
        pickedId = pickedId
    )

    private fun show(state: FolderSheetUiState, fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                FolderSheetContent(
                    state = state,
                    onClose = {},
                    onBrowse = {},
                    onPick = {},
                    onStartCreate = {},
                    onNameChange = {},
                    onSubmitCreate = {},
                    onCancelCreate = {},
                    onConfirm = {},
                    onRetry = {}
                )
            }
        }
    }

    @Test
    fun move_mode_shows_its_title_subtitle_crumbs_and_confirm() {
        show(browse(FolderSheetMode.Move(3, "Home"), pickedId = 8))

        compose.onNodeWithText("Move 3 bookmarks").assertIsDisplayed()
        compose.onNodeWithText("From Home").assertIsDisplayed()
        compose.onNodeWithText("Home").assertExists()
        compose.onNodeWithText("Programming").assertExists()
        compose.onNodeWithText("Move to Rust").assertIsEnabled()
    }

    @Test
    fun choose_mode_shows_its_title_subtitle_and_confirm() {
        show(browse(FolderSheetMode.Choose("Home"), pickedId = 7))

        compose.onNodeWithText("Save in").assertIsDisplayed()
        compose.onNodeWithText("Now: Home").assertIsDisplayed()
        compose.onNodeWithText("Save in Kotlin").assertIsEnabled()
    }

    @Test
    fun create_mode_shows_its_title_subtitle_and_actions() {
        show(
            FolderSheetUiState(
                visible = true,
                mode = FolderSheetMode.Create(standalone = true),
                folderId = 4,
                path = listOf(home, programming),
                create = CreateForm(
                    name = "Rust",
                    error = "Programming already has a folder named Rust. Pick another name."
                )
            )
        )

        compose.onNodeWithText("New folder").assertIsDisplayed()
        compose.onNodeWithText("Create in: Home / Programming").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithText("Create folder").assertIsEnabled()
        compose.onNodeWithText(
            "Programming already has a folder named Rust. Pick another name."
        ).assertIsDisplayed()
    }

    @Test
    fun a_folder_without_a_real_name_reads_untitled() {
        assertEquals(FolderSheetCopy.UNTITLED, FolderSheetCopy.displayName(5, " "))
        assertEquals(FolderSheetCopy.UNTITLED, FolderSheetCopy.displayName(5, "undefined"))
        show(browse(FolderSheetMode.Move(1, "Home")))

        compose.onNodeWithContentDescription("Untitled folder").assertExists()
    }

    @Test
    fun with_nothing_picked_the_confirm_is_disabled_and_asks_for_a_folder() {
        show(browse(FolderSheetMode.Move(3, "Home")))

        compose.onNodeWithText("Pick a folder").assertIsNotEnabled()
        compose.onNodeWithText("Programming").assertIsNotSelected()
    }

    @Test
    fun the_folder_on_show_can_itself_be_picked_from_its_crumb() {
        show(browse(FolderSheetMode.Move(3, "Recents"), pickedId = programming.id))

        compose.onNodeWithText("Programming").assertIsSelected()
        compose.onNodeWithText("Move to Programming").assertIsEnabled()
    }

    @Test
    fun rows_are_radio_buttons_and_the_sheet_names_its_pane() {
        show(browse(FolderSheetMode.Move(3, "Home"), pickedId = 8))

        val radios = compose.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        ).fetchSemanticsNodes()
        // The three rows, and the crumb of the folder on show.
        assertEquals(4, radios.size)
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(radio and hasContentDescription("Rust")).assertIsSelected()
        compose.onNode(radio and hasContentDescription("Kotlin")).assertIsNotSelected()
        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Move 3 bookmarks")
        )
            .assertExists()
    }

    @Test
    fun rows_and_chevrons_keep_48dp_targets_at_double_font_size() {
        show(browse(FolderSheetMode.Move(3, "Home")), fontScale = 2f)

        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .fetchSemanticsNodes()
            .forEach { node ->
                val height = with(compose.density) { node.touchBoundsInRoot.height.toDp() }
                val width = with(compose.density) { node.touchBoundsInRoot.width.toDp() }
                assertTrue("row height $height", height >= 48.dp)
                assertTrue("row width $width", width >= 48.dp)
            }
        val chevrons = compose.onAllNodesWithContentDescription("Open", substring = true)
        val chevronNodes = chevrons.fetchSemanticsNodes()
        assertEquals(1, chevronNodes.size)
        assertEquals(
            "Open Rust",
            chevronNodes.single().config[SemanticsProperties.ContentDescription].single()
        )
        val bounds = chevrons[0].getUnclippedBoundsInRoot()
        assertTrue(bounds.height >= 48.dp && bounds.width >= 48.dp)
    }
}

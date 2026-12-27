package xyz.graphitenerd.tassel

import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.data.appstate.WideNavForm
import xyz.graphitenerd.tassel.navigation.FOLDER_ID_METADATA
import xyz.graphitenerd.tassel.navigation.FolderPane
import xyz.graphitenerd.tassel.navigation.FolderPaneSceneStrategy
import xyz.graphitenerd.tassel.navigation.LocalFolderPane
import xyz.graphitenerd.tassel.navigation.NavChrome
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.navigation.navChrome
import xyz.graphitenerd.tassel.navigation.showFolderBeside
import xyz.graphitenerd.tassel.navigation.showFolders
import xyz.graphitenerd.tassel.navigation.showRecents
import xyz.graphitenerd.tassel.navigation.showSettings
import xyz.graphitenerd.tassel.screens.folders.FolderEvent
import xyz.graphitenerd.tassel.screens.folders.FolderScreen
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
import xyz.graphitenerd.tassel.screens.settings.SettingsAccount
import xyz.graphitenerd.tassel.screens.settings.SettingsContent
import xyz.graphitenerd.tassel.screens.settings.SettingsUiState
import xyz.graphitenerd.tassel.screens.settings.WIDE_NAV_HELP
import xyz.graphitenerd.tassel.ui.NavRail
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/**
 * Wide windows: which navigation the frame draws, what the top-level destinations do to the back
 * stack, the rail and the Settings choice, and folder state kept across a fold and a restore.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WideWindowTest {

    @get:Rule
    val compose = createComposeRule()

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun the_frame_draws_the_bar_the_pane_bar_or_the_rail() {
        val add = TasselRoute.AddBookmark()
        val folders = TasselRoute.Folders()
        val tops = listOf(TasselRoute.Recents, folders, TasselRoute.Settings, add, null)

        val compact = WideNavForm.entries.flatMap { form ->
            tops.map { navChrome(wide = false, form = form, top = it) }
        }
        val expectedCompact = listOf(
            NavChrome.BAR, NavChrome.BAR, NavChrome.NONE, NavChrome.NONE, NavChrome.NONE
        )
        assertEquals(expectedCompact + expectedCompact, compact)

        assertEquals(
            listOf(
                NavChrome.BAR, NavChrome.PANE_BAR, NavChrome.NONE, NavChrome.NONE, NavChrome.NONE
            ),
            tops.map { navChrome(wide = true, form = WideNavForm.BOTTOM_BAR, top = it) }
        )
        assertEquals(
            listOf(NavChrome.RAIL, NavChrome.RAIL, NavChrome.RAIL, NavChrome.NONE, NavChrome.NONE),
            tops.map { navChrome(wide = true, form = WideNavForm.RAIL, top = it) }
        )
    }

    @Test
    fun the_destinations_edit_the_back_stack() {
        val stack = mutableListOf<NavKey>(
            TasselRoute.Recents,
            TasselRoute.Folders(1),
            TasselRoute.Folders(5),
            TasselRoute.AddBookmark(5)
        )
        stack.showFolders()
        assertEquals(listOf(TasselRoute.Recents, TasselRoute.Folders(1)), stack)

        stack.showRecents()
        assertEquals(listOf<NavKey>(TasselRoute.Recents), stack)

        stack.showFolders()
        assertEquals(listOf(TasselRoute.Recents, TasselRoute.Folders()), stack)

        stack.showSettings()
        stack.showSettings()
        assertEquals(
            listOf(TasselRoute.Recents, TasselRoute.Folders(), TasselRoute.Settings),
            stack
        )

        // From a lone Home the folder is pushed, and becomes the detail.
        val panes = mutableListOf<NavKey>(TasselRoute.Recents, TasselRoute.Folders(1))
        panes.showFolderBeside(5)
        assertEquals(
            listOf(TasselRoute.Recents, TasselRoute.Folders(1), TasselRoute.Folders(5)),
            panes
        )
        // A sibling replaces the detail; the open folder again changes nothing.
        panes.showFolderBeside(9)
        assertEquals(
            listOf(TasselRoute.Recents, TasselRoute.Folders(1), TasselRoute.Folders(9)),
            panes
        )
        panes.showFolderBeside(9)
        assertEquals(
            listOf(TasselRoute.Recents, TasselRoute.Folders(1), TasselRoute.Folders(9)),
            panes
        )
    }

    @Test
    fun the_rail_has_three_tabs_with_settings_at_its_foot() {
        val clicks = mutableListOf<String>()
        compose.setContent {
            TasselTheme {
                NavRail(
                    current = ToggleButtonState.FOLDERS,
                    onRecents = { clicks += "recents" },
                    onFolders = { clicks += "folders" },
                    onSettings = { clicks += "settings" },
                    modifier = Modifier.height(640.dp)
                )
            }
        }

        val recents = compose.onNode(hasText("Recents") and isTab)
        val folders = compose.onNode(hasText("Folders") and isTab)
        val settings = compose.onNode(hasText("Settings") and isTab)

        recents.assertIsNotSelected()
        folders.assertIsSelected()
        settings.assertIsNotSelected()
        listOf(recents, folders, settings).forEach {
            it.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        assertTrue(settings.getBoundsInRoot().top >= folders.getBoundsInRoot().bottom)

        recents.performClick()
        folders.performClick()
        settings.performClick()
        assertEquals(listOf("recents", "folders", "settings"), clicks)
    }

    @Test
    fun settings_offers_the_bottom_bar_or_the_rail() {
        val chosen = mutableListOf<WideNavForm>()
        compose.setContent {
            TasselTheme {
                SettingsContent(
                    state = SettingsUiState(
                        themeChoice = ThemeChoice.SYSTEM,
                        account = SettingsAccount.SignedOut,
                        version = "1.0",
                        wideNavForm = WideNavForm.RAIL
                    ),
                    onThemeChosen = {},
                    onSignIn = {},
                    onSignOut = {},
                    onBack = {},
                    onWideNavFormChosen = { chosen += it }
                )
            }
        }

        val group = hasContentDescription(WIDE_NAV_NAME)
        compose.onNodeWithText(WIDE_NAV_NAME).performScrollTo().assertIsDisplayed()
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        val bottomBar = compose.onNode(hasText("Bottom bar") and radio and hasAnyAncestor(group))
        compose.onNode(hasText("Rail") and radio and hasAnyAncestor(group)).assertIsSelected()
        bottomBar.assertIsNotSelected()
        compose.onNodeWithText(WIDE_NAV_HELP).performScrollTo().assertIsDisplayed()

        bottomBar.performScrollTo().performClick()
        assertEquals(listOf(WideNavForm.BOTTOM_BAR), chosen)
    }

    @Test
    fun a_fold_and_a_restore_keep_the_open_folder_and_its_selection() {
        val repo = FakeRepository()
        val dispatcher = UnconfinedTestDispatcher()
        val backStack = NavBackStack<NavKey>(
            TasselRoute.Recents,
            TasselRoute.Folders(1),
            TasselRoute.Folders(2),
            TasselRoute.Folders(READING)
        )
        val models = mutableMapOf<Long, FolderViewModel>()
        val strategy = FolderPaneSceneStrategy(footer = {})
        var wide by mutableStateOf(true)
        var shown by mutableStateOf(true)
        val restoration = StateRestorationTester(compose)

        restoration.setContent {
            if (shown) {
                NavDisplay(
                    backStack = backStack,
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator()
                    ),
                    sceneStrategies = if (wide) listOf(strategy) else emptyList(),
                    entryProvider = entryProvider {
                        entry<TasselRoute.Recents> { Text("Recents") }
                        entry<TasselRoute.Folders>(
                            metadata = { mapOf(FOLDER_ID_METADATA to it.folderId) }
                        ) { key ->
                            // The entry's own saved state, as Hilt gives it in the app.
                            val vm = viewModel {
                                FolderViewModel(
                                    repo,
                                    repo,
                                    dispatcher,
                                    createSavedStateHandle(),
                                    key.folderId
                                )
                            }
                            models[key.folderId] = vm
                            Text("Folder ${key.folderId}")
                        }
                    }
                )
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) { READING in models }

        val picked = bookmarks.filter { it.folderId == READING }.take(2).map { it.id }.toSet()
        val reading = models.getValue(READING)
        compose.runOnIdle {
            reading.onEvent(FolderEvent.EnterSelectionMode)
            picked.forEach { reading.onEvent(FolderEvent.ToggleBookmark(it)) }
        }
        // waitUntil only moves the clock; waiting for idle tells the transform about the change first.
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 5_000) { reading.selection.value.bookmarks == picked }

        fun assertKept(sameModel: Boolean) {
            compose.waitForIdle()
            assertEquals(TasselRoute.Folders(READING), backStack.last())
            val now = models.getValue(READING)
            if (sameModel) assertSame(reading, now)
            compose.waitUntil(timeoutMillis = 5_000) { now.selection.value.bookmarks == picked }
            assertTrue(now.selection.value.isSelectionMode)
        }

        compose.runOnIdle { wide = false }
        assertKept(sameModel = true)
        compose.onNodeWithText("Folder $READING").assertIsDisplayed()

        compose.runOnIdle { wide = true }
        assertKept(sameModel = true)

        restoration.emulateSavedInstanceStateRestore()
        assertKept(sameModel = false)

        // The entries end on the main thread, before the rule tears the window down.
        compose.runOnIdle { shown = false }
        compose.waitForIdle()
    }

    /**
     * Shows Home in [pane], long-presses a folder and taps Select all; gives the selected folders
     * and bookmarks.
     */
    private fun selectAllIn(pane: FolderPane): Pair<Set<Long>, Set<Long>> {
        val repo = FakeRepository(sheetTreeBookmarks(), sheetTreeFolders)
        val vm = FolderViewModel(repo, repo, UnconfinedTestDispatcher())
        compose.setContent {
            TasselTheme {
                CompositionLocalProvider(LocalFolderPane provides pane) { FolderScreen(vm) }
            }
        }
        compose.onNodeWithContentDescription("Programming, Empty")
            .performTouchInput { longClick() }
        compose.waitForIdle()
        compose.awaitText("1 selected")
        compose.onNodeWithContentDescription("Select all").performClick()
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 5_000) { vm.selection.value.folders.size > 1 }
        return vm.selection.value.let { it.folders to it.bookmarks }
    }

    @Test
    fun select_all_in_the_folder_list_pane_takes_no_bookmark_that_it_does_not_show() {
        val (folders, bookmarks) = selectAllIn(FolderPane.List(openFolderId = 2))

        assertEquals(sheetTreeFolders.filter { it.parentId == 1L }.map { it.id }.toSet(), folders)
        assertEquals(emptySet<Long>(), bookmarks)
        compose.onNodeWithText("${folders.size} selected").assertExists()
    }

    @Test
    fun select_all_takes_the_bookmarks_where_they_show_beside_the_folders() {
        val (folders, bookmarks) = selectAllIn(FolderPane.Both)

        assertEquals(sheetTreeFolders.filter { it.parentId == 1L }.map { it.id }.toSet(), folders)
        assertEquals(setOf(101L, 102L, 103L), bookmarks)
    }

    private companion object {
        /** The folder the fixture bookmarks are in. */
        const val READING = 5L

        const val WIDE_NAV_NAME = "Navigation on wide windows"
    }
}

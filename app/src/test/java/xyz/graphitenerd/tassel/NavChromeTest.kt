package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.ui.BottomNavButton
import xyz.graphitenerd.tassel.ui.NavDrawerContent
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The bottom bar's tabs and the drawer: how they are announced, opened and what they hold. */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class NavChromeTest {

    @get:Rule
    val compose = createComposeRule()

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun bothTabsAreTabsAndOnlyTheCurrentOneIsSelected() {
        compose.setContent {
            TasselTheme(darkTheme = false) {
                BottomNavButton(ToggleButtonState.RECENTS, onRecents = {}, onFolders = {})
            }
        }
        compose.onNodeWithText("Recents").assert(isTab).assertIsSelected()
        compose.onNodeWithText("Folders").assert(isTab).assertIsNotSelected()
    }

    @Test
    fun choosingATabMovesTheSelection() {
        var current by mutableStateOf(ToggleButtonState.RECENTS)
        var folders = 0
        compose.setContent {
            TasselTheme(darkTheme = false) {
                BottomNavButton(
                    current,
                    onRecents = { current = ToggleButtonState.RECENTS },
                    onFolders = {
                        folders++
                        current = ToggleButtonState.FOLDERS
                    }
                )
            }
        }
        compose.onNodeWithText("Folders").performClick()
        assertEquals(1, folders)
        compose.onNodeWithText("Folders").assertIsSelected()
        compose.onNodeWithText("Recents").assertIsNotSelected()
    }

    private lateinit var drawer: DrawerState

    private fun setDrawer(
        signedIn: Boolean,
        onSettings: () -> Unit = {},
        onSignOut: () -> Unit = {}
    ) {
        compose.setContent {
            TasselTheme(darkTheme = false) {
                drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                ModalNavigationDrawer(
                    drawerState = drawer,
                    gesturesEnabled = true,
                    drawerContent = {
                        ModalDrawerSheet(drawerState = drawer) {
                            NavDrawerContent(
                                signedIn = signedIn,
                                onSettingsClick = onSettings,
                                onSignOutClick = onSignOut,
                                onCloseDrawer = { scope.launch { drawer.close() } }
                            )
                        }
                    }
                ) {
                    Box(Modifier.fillMaxSize().testTag("content")) {
                        Text("Bookmarks")
                    }
                }
            }
        }
    }

    @Test
    fun aSwipeFromTheEdgeOpensTheDrawer() {
        setDrawer(signedIn = false)
        assertTrue(drawer.isClosed)
        compose.onNodeWithTag("content").performTouchInput {
            swipeRight(startX = left + 1f, endX = right - 1f)
        }
        compose.waitForIdle()
        assertTrue(drawer.isOpen)
        compose.onNodeWithText("Tassel").assertExists()
    }

    @Test
    fun settingsClosesTheDrawerAndOpensSettings() {
        var settings = 0
        setDrawer(signedIn = false, onSettings = { settings++ })
        openDrawer()
        compose.onNodeWithText("Settings").performClick()
        compose.waitForIdle()
        assertEquals(1, settings)
        assertTrue(drawer.isClosed)
    }

    @Test
    fun signedOutTheDrawerHasNoSignOut() {
        setDrawer(signedIn = false)
        openDrawer()
        compose.onNodeWithText("Settings").assertExists()
        compose.onNodeWithText("Appearance, account").assertExists()
        compose.onAllNodesWithText("Sign out").assertCountEquals(0)
        compose.onAllNodesWithText("About").assertCountEquals(0)
    }

    @Test
    fun signedInTheDrawerOffersSignOut() {
        var signedOut = 0
        setDrawer(signedIn = true, onSignOut = { signedOut++ })
        openDrawer()
        compose.onNodeWithText("Bookmarks stay on this phone").assertExists()
        compose.onNodeWithText("Sign out").performClick()
        compose.waitForIdle()
        assertEquals(1, signedOut)
        assertTrue(drawer.isClosed)
    }

    private fun openDrawer() {
        compose.onNodeWithTag("content").performTouchInput {
            swipeRight(startX = left + 1f, endX = right - 1f)
        }
        compose.waitForIdle()
        assertTrue(drawer.isOpen)
    }
}

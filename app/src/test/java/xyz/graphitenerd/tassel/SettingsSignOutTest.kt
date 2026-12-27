package xyz.graphitenerd.tassel

import androidx.appstate.statestore.StateStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.appstate.NavigationSettings
import xyz.graphitenerd.tassel.data.appstate.NightModeApplier
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.SignOutCopy
import xyz.graphitenerd.tassel.screens.SignOutDialog
import xyz.graphitenerd.tassel.screens.settings.SettingsScreen
import xyz.graphitenerd.tassel.screens.settings.SettingsViewModel
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Sign out as the person taps it in Settings, with the app's own data and sync behind it. */
@RunWith(AndroidJUnit4::class)
class SettingsSignOutTest {

    @get:Rule
    val compose = createComposeRule()

    private val cloud = FakeCloud()
    private val phone = Phone(cloud, signedIn = true)

    @After
    fun close() = phone.close()

    @Test
    fun offline_it_warns_and_cancel_keeps_all_then_online_the_phone_is_empty_and_the_theme_stays() {
        val store = StateStore()
        val settings =
            SettingsViewModel(ThemeSettings(store, NightModeApplier { }), NavigationSettings(store))
        settings.onThemeChosen(ThemeChoice.DARK)
        cloud.offline = true
        phone.save(Bookmark(id = 1, rawUrl = "https://site.example/1", folderId = 1))
        phone.settle()
        compose.setContent {
            TasselTheme(darkTheme = false) {
                SettingsScreen(account = phone.account, settingsViewModel = settings)
                SignOutDialog(phone.account, onSignedOut = {})
            }
        }

        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        compose.awaitText("1 bookmark would be lost")
        compose.onNodeWithText(SignOutCopy.CANCEL).performClick()
        compose.awaitGone("1 bookmark would be lost")
        assertTrue(phone.accounts.hasUser())
        assertEquals(listOf(1L), phone.all().map { it.id })

        cloud.offline = false
        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        compose.awaitText("Sign in to sync")
        compose.awaitGone(SignOutCopy.WORKING)

        assertFalse(phone.accounts.hasUser())
        assertTrue(phone.all().isEmpty())
        assertEquals(setOf("1"), cloud.bookmarks.keys)
        assertEquals(ThemeChoice.DARK, settings.themeChoice.value)
        compose.onNodeWithText("Sign in to sync").performScrollTo().assertIsDisplayed()
        // True of the empty phone, and of a full one.
        compose.onNodeWithText("New bookmarks are saved only on this phone").assertExists()
    }
}

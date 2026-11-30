package xyz.graphitenerd.tassel

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.appstate.statestore.StateStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.appstate.AppStateSync
import xyz.graphitenerd.tassel.data.appstate.NavigationSettings
import xyz.graphitenerd.tassel.data.appstate.NightModeApplier
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.data.appstate.ThemeChoiceKey
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings
import xyz.graphitenerd.tassel.screens.settings.SettingsViewModel
import xyz.graphitenerd.tassel.ui.theme.PlatformNightMode
import xyz.graphitenerd.tassel.ui.theme.resolveDarkTheme

/** The theme the person chose is there on the first frame, follows them, and reaches the platform. */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ThemeChoiceTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** A scope whose work never runs: what [AppStateSync.start] sets up before any coroutine does. */
    private val idle = CoroutineScope(SupervisorJob() + Executor { }.asCoroutineDispatcher())

    @After
    fun stop() = idle.cancel()

    private fun startWith(text: String?): StateStore {
        val file = File(tmp.root, "app_state.json")
        if (text != null) file.writeText(text)
        val store = StateStore()
        AppStateSync(store, file.path, idle).start()
        return store
    }

    @Test
    fun aStoredChoiceIsThereBeforeAnyCoroutineRuns() {
        val store = startWith("""{"theme_choice":"\"DARK\""}""")
        assertEquals(ThemeChoice.DARK, store.getState(ThemeChoiceKey).value)
    }

    @Test
    fun noFileGivesSystem() {
        assertEquals(ThemeChoice.SYSTEM, startWith(null).getState(ThemeChoiceKey).value)
    }

    @Test
    fun aDamagedFileGivesSystemWithoutThrowing() {
        assertEquals(ThemeChoice.SYSTEM, startWith("{not json").getState(ThemeChoiceKey).value)
    }

    @Test
    fun resolveDarkThemeFollowsTheChoice() {
        assertTrue(resolveDarkTheme(ThemeChoice.SYSTEM, systemDark = true))
        assertFalse(resolveDarkTheme(ThemeChoice.SYSTEM, systemDark = false))
        assertFalse(resolveDarkTheme(ThemeChoice.LIGHT, systemDark = true))
        assertFalse(resolveDarkTheme(ThemeChoice.LIGHT, systemDark = false))
        assertTrue(resolveDarkTheme(ThemeChoice.DARK, systemDark = true))
        assertTrue(resolveDarkTheme(ThemeChoice.DARK, systemDark = false))
    }

    @Test
    fun choosingKeepsTheChoiceAndAppliesIt() {
        val applied = mutableListOf<ThemeChoice>()
        val store = StateStore()
        val settings = ThemeSettings(store, NightModeApplier { applied += it })

        settings.choose(ThemeChoice.LIGHT)

        assertEquals(ThemeChoice.LIGHT, store.getState(ThemeChoiceKey).value)
        assertEquals(ThemeChoice.LIGHT, settings.choice.value)
        assertEquals(listOf(ThemeChoice.LIGHT), applied)
    }

    @Test
    fun theStoredChoiceIsAppliedAtStart() {
        val applied = mutableListOf<ThemeChoice>()
        val store = StateStore()
        store.setState(ThemeChoiceKey, ThemeChoice.DARK)

        ThemeSettings(store, NightModeApplier { applied += it }).applyStoredNightMode()

        assertEquals(listOf(ThemeChoice.DARK), applied)
    }

    @Test
    fun platformNightModeSetsTheApplicationNightMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(UiModeManager::class.java)
        val platform = PlatformNightMode(context)

        platform.apply(ThemeChoice.LIGHT)
        assertEquals(UiModeManager.MODE_NIGHT_NO, shadowOf(manager).applicationNightMode)
        platform.apply(ThemeChoice.DARK)
        assertEquals(UiModeManager.MODE_NIGHT_YES, shadowOf(manager).applicationNightMode)
        platform.apply(ThemeChoice.SYSTEM)
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, shadowOf(manager).applicationNightMode)
    }

    @Test
    fun settingsShowsTheChosenTheme() {
        val store = StateStore()
        val viewModel = SettingsViewModel(
            ThemeSettings(store, NightModeApplier { }),
            NavigationSettings(store)
        )

        viewModel.onThemeChosen(ThemeChoice.DARK)

        assertEquals(ThemeChoice.DARK, viewModel.themeChoice.value)
    }
}

package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.navigation.tasselSavedStateConfiguration
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel

/** The back stack is saved and restored whole, and each entry keeps ViewModels of its own. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class NavigationTest {

    @get:Rule
    val compose = createComposeRule()

    private val stackSerializer = NavBackStackSerializer(PolymorphicSerializer(NavKey::class))

    @Test
    fun every_route_is_registered_for_saving() {
        val names = TasselRoute.serializer().descriptor.getElementDescriptor(
            1
        ).elementNames.toList()
        assertTrue(names.isNotEmpty())
        names.forEach { name ->
            assertNotNull(
                "$name is not registered",
                tasselSavedStateConfiguration.serializersModule.getPolymorphic(NavKey::class, name)
            )
        }
    }

    @Test
    fun a_back_stack_comes_back_equal_after_saving() {
        val stack = NavBackStack<NavKey>(
            TasselRoute.Recents,
            TasselRoute.Folders(1),
            TasselRoute.Folders(5),
            TasselRoute.Folders(9),
            TasselRoute.SmartCollection("unread"),
            TasselRoute.AddBookmark(5),
            TasselRoute.EditBookmark(42),
            TasselRoute.Settings,
            TasselRoute.Login
        )

        val saved = encodeToSavedState(stackSerializer, stack, tasselSavedStateConfiguration)
        val restored = decodeFromSavedState(stackSerializer, saved, tasselSavedStateConfiguration)

        assertEquals(stack.toList(), restored.toList())
    }

    @Test
    fun each_folder_entry_has_its_own_view_model_and_popping_clears_it() {
        val repo = FakeRepository()
        val dispatcher = UnconfinedTestDispatcher()
        val backStack = NavBackStack<NavKey>(TasselRoute.Recents, TasselRoute.Folders(1))
        val models = mutableMapOf<Long, FolderViewModel>()

        compose.setContent {
            NavDisplay(
                backStack = backStack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator()
                ),
                entryProvider = entryProvider {
                    entry<TasselRoute.Recents> { Text("Recents") }
                    entry<TasselRoute.Folders> { key ->
                        val vm = viewModel {
                            FolderViewModel(
                                repo,
                                repo,
                                dispatcher,
                                SavedStateHandle(),
                                key.folderId
                            )
                        }
                        models[key.folderId] = vm
                        Text("Folder ${key.folderId}")
                    }
                }
            )
        }
        compose.waitForIdle()

        // waitUntil only moves the clock; waiting for idle tells Compose about the change first.
        compose.runOnIdle { backStack.add(TasselRoute.Folders(5)) }
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 5_000) { 5L in models }

        val home = models.getValue(1)
        val work = models.getValue(5)
        assertNotSame(home, work)
        assertEquals(1L, home.currentFolderId)
        assertEquals(5L, work.currentFolderId)

        compose.runOnIdle { backStack.removeLastOrNull() }
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 5_000) { !work.viewModelScope.isActive }

        assertFalse(work.viewModelScope.isActive)
        assertTrue(home.viewModelScope.isActive)
    }
}

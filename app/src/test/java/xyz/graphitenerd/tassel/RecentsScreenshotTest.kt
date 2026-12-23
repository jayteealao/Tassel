package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.screens.recents.RecentScreenState
import xyz.graphitenerd.tassel.ui.BottomNavButton
import xyz.graphitenerd.tassel.ui.NavDrawerContent
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** Recents and its drawer as the person sees them, in both themes, against the recorded goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class RecentsScreenshotTest {

    private val bookmarks = listOf(
        Bookmark(id = 1, rawUrl = "https://kotlinlang.org/docs/coroutines-overview.html", title = "Coroutines overview"),
        Bookmark(id = 2, rawUrl = "https://www.nytimes.com/2026/11/28/style/slow-reading.html", title = "The case for reading slowly, one page at a time"),
        Bookmark(id = 3, rawUrl = "https://developer.android.com/develop/ui/compose/layouts/insets"),
        Bookmark(id = 4, rawUrl = "https://www.seriouseats.com/sourdough-guide", title = "A beginner's guide to sourdough"),
        Bookmark(id = 5, rawUrl = "https://github.com/square/okhttp", title = "square/okhttp: Square's meticulous HTTP client")
    )

    private val chips = listOf(
        SmartCollectionWithCount(SmartCollection.ReadLater, 23),
        SmartCollectionWithCount(SmartCollection.RecentlyAdded, 12),
        SmartCollectionWithCount(SmartCollection.Favorites, 9)
    )

    private fun states(refresh: LoadState) = LoadStates(
        refresh = refresh,
        prepend = LoadState.NotLoading(endOfPaginationReached = true),
        append = LoadState.NotLoading(endOfPaginationReached = true)
    )

    private val full = PagingData.from(bookmarks, states(LoadState.NotLoading(true)))

    /** Recents inside the app frame: the screen over the bottom bar. */
    @Composable
    private fun Frame(data: PagingData<Bookmark>) {
        Column(Modifier.fillMaxSize().background(tasselColors().ground)) {
            val items = remember { MutableStateFlow(data) }.collectAsLazyPagingItems()
            Column(Modifier.weight(1f)) {
                RecentScreen(
                    bookmarks = items,
                    recentScreenState = RecentScreenState(),
                    smartCollections = chips
                )
            }
            BottomNavButton(ToggleButtonState.RECENTS, onRecents = {}, onFolders = {})
        }
    }

    @Composable
    private fun Drawer() {
        val colors = tasselColors()
        ModalNavigationDrawer(
            drawerState = rememberDrawerState(DrawerValue.Open),
            scrimColor = colors.scrim,
            drawerContent = {
                ModalDrawerSheet(
                    drawerShape = RoundedCornerShape(
                        topEnd = DesignTokens.Radius.radiusLg,
                        bottomEnd = DesignTokens.Radius.radiusLg
                    ),
                    drawerContainerColor = colors.surfaceRaised,
                    drawerContentColor = colors.text,
                    drawerTonalElevation = 0.dp
                ) {
                    NavDrawerContent(
                        signedIn = true,
                        onSettingsClick = {},
                        onSignOutClick = {},
                        onCloseDrawer = {}
                    )
                }
            }
        ) {
            Frame(full)
        }
    }

    @Test
    fun recentsLight() {
        captureRoboImage("src/test/screenshots/recents_light.png") {
            TasselTheme(darkTheme = false) { Frame(full) }
        }
    }

    @Test
    fun recentsDark() {
        captureRoboImage("src/test/screenshots/recents_dark.png") {
            TasselTheme(darkTheme = true) { Frame(full) }
        }
    }

    @Test
    fun recentsEmptyLight() {
        captureRoboImage("src/test/screenshots/recents_empty_light.png") {
            TasselTheme(darkTheme = false) {
                Frame(PagingData.from(emptyList(), states(LoadState.NotLoading(true))))
            }
        }
    }

    @Test
    fun recentsLoadingLight() {
        captureRoboImage("src/test/screenshots/recents_loading_light.png") {
            TasselTheme(darkTheme = false) { Frame(PagingData.empty(states(LoadState.Loading))) }
        }
    }

    @Test
    fun navDrawerLight() {
        captureRoboImage("src/test/screenshots/nav_drawer_light.png") {
            TasselTheme(darkTheme = false) { Drawer() }
        }
    }

    @Test
    fun navDrawerDark() {
        captureRoboImage("src/test/screenshots/nav_drawer_dark.png") {
            TasselTheme(darkTheme = true) { Drawer() }
        }
    }
}

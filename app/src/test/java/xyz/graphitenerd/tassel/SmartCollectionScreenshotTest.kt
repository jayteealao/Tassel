package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionScreen
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionUiState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The collection "This week", and its selection, as the person sees them, against the goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class SmartCollectionScreenshotTest {

    private val loaded = LoadStates(
        refresh = LoadState.NotLoading(true),
        prepend = LoadState.NotLoading(true),
        append = LoadState.NotLoading(true)
    )

    /** The twelve rows saved this week. */
    private val thisWeek = listOf(
        Bookmark(
            id = 1,
            rawUrl = "https://ardia.dev/",
            title = "Ardia · a free Arc alternative for Mac, built on Chromium"
        ),
        Bookmark(
            id = 2,
            rawUrl = "https://pub.dev/packages/motor",
            title = "motor 2.0.0-dev.0 | Flutter package"
        ),
        Bookmark(id = 3, rawUrl = "https://ui.effect.website/", title = "Introducing Effect UI"),
        Bookmark(
            id = 4,
            rawUrl = "https://kevinkern.dev/agentic-coding",
            title = "Agentic coding meta and tier list | Kevin Kern"
        ),
        Bookmark(id = 5, rawUrl = "https://d2l.ai/", title = "Dive into Deep Learning"),
        Bookmark(id = 6, rawUrl = "https://anoma.ly/hex", title = "Hex: local voice dictation"),
        Bookmark(
            id = 7,
            rawUrl = "https://hilo.dapan.es/",
            title = "hilo: a drive for your agents"
        ),
        Bookmark(
            id = 8,
            rawUrl = "https://flashdrive.ai/",
            title = "FlashDrive | A shared drive for AI agents"
        ),
        Bookmark(
            id = 9,
            rawUrl = "https://loupe.pics/",
            title = "Loupe — Free Screenshot & Screen Recorder for Mac"
        ),
        Bookmark(
            id = 10,
            rawUrl = "https://mole.fit/",
            title = "Mole · Keep your Mac clean and light"
        ),
        Bookmark(
            id = 11,
            rawUrl = "https://plotter.pasqualevitiello.com/",
            title = "Plotter — A language for drawing"
        ),
        Bookmark(
            id = 12,
            rawUrl = "https://ramp.com/glass",
            title = "Glass — The AI workspace where knowledge compounds"
        )
    )

    /** Three rows to select, one with no title, above the first rows of the week. */
    private val picked = listOf(
        Bookmark(
            id = 21,
            rawUrl = "https://github.com/SmartToolFactory/Compose-Colorful-Sliders",
            title = "GitHub - SmartToolFactory/Compose-Colorful-Sliders: Colorful Sliders " +
                "written with Jetpack Compose that enliven default sliders with track and " +
                "thumb dimensions"
        ),
        Bookmark(id = 22, rawUrl = "https://booking.qatarairways.com/", title = "Access Denied"),
        Bookmark(id = 23, rawUrl = "https://tk.rhys.dev/")
    )

    @Composable
    private fun Screen(rows: List<Bookmark>, state: SmartCollectionUiState) {
        val items = remember { MutableStateFlow(PagingData.from(rows, loaded)) }
            .collectAsLazyPagingItems()
        SmartCollectionScreen(
            collection = SmartCollection.RecentlyAdded,
            bookmarks = items,
            state = state,
            onEvent = {},
            onBackClick = {},
            count = thisWeek.size
        )
    }

    @Test
    fun smartCollectionLight() {
        captureRoboImage("src/test/screenshots/smart_collection_light.png") {
            TasselTheme(darkTheme = false) { Screen(thisWeek, SmartCollectionUiState()) }
        }
    }

    @Test
    fun smartCollectionDark() {
        captureRoboImage("src/test/screenshots/smart_collection_dark.png") {
            TasselTheme(darkTheme = true) { Screen(thisWeek, SmartCollectionUiState()) }
        }
    }

    @Test
    fun smartCollectionSelectionLight() {
        val selection = SmartCollectionUiState(
            selectedBookmarks = picked.map { it.id }.toSet(),
            isSelectionMode = true
        )
        captureRoboImage("src/test/screenshots/smart_collection_selection_light.png") {
            TasselTheme(darkTheme = false) { Screen(picked + thisWeek, selection) }
        }
    }
}

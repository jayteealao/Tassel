package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.screens.folders.FolderListUi
import xyz.graphitenerd.tassel.screens.folders.FolderScreenContent
import xyz.graphitenerd.tassel.ui.BottomNavButton
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.folderRows
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** The first six rows of Home, and of the collection "This week". */
val firstRows = listOf(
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
    Bookmark(id = 6, rawUrl = "https://anoma.ly/hex", title = "Hex: local voice dictation")
)

/**
 * Folders as the person sees it, against the goldens: Home in both themes, a deep folder with long
 * names and titles, an empty folder, and the first load.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class FolderScreenshotTest {

    private val home = FolderCrumb(1, "Home")

    /** The folders of Home, as the approved page lists them; "undefined" shows as untitled. */
    private val homeFolders = folderRows(
        listOf(
            FolderSummary(10, "Programming", 1, 16, 19),
            FolderSummary(11, "story", 1, 37, 0),
            FolderSummary(12, "Media server setup", 1, 10, 1),
            FolderSummary(13, "OT", 1, 13, 0),
            FolderSummary(14, "speed dial", 1, 13, 0),
            FolderSummary(15, "undefined", 1, 12, 2)
        )
    )

    /** The first six bookmarks of Home, then the rest of its 564 below the fold. */
    private val homeBookmarks = firstRows + filler(from = 7, count = 558)

    /** Articles, under Home / Programming / Rust: seven folders, one with a long name. */
    private val articlesPath = listOf(
        home,
        FolderCrumb(10, "Programming"),
        FolderCrumb(20, "Rust"),
        FolderCrumb(30, "Articles")
    )

    private val articlesFolders = folderRows(
        listOf(
            FolderSummary(31, "Project tuts", 30, 13, 0),
            FolderSummary(32, "Data Science", 30, 9, 0),
            FolderSummary(33, "Serde", 30, 0, 0),
            FolderSummary(34, "Macros", 30, 0, 0),
            FolderSummary(35, "Async", 30, 0, 0),
            FolderSummary(36, "Concurrency", 30, 0, 0),
            FolderSummary(
                id = 37,
                name = "Lifetimes, traits, borrows and the rules of the borrow checker",
                parentId = 30,
                bookmarkCount = 0,
                folderCount = 0
            )
        )
    )

    /** The approved long, refused and untitled rows, then the rest of the seventeen. */
    private val articlesBookmarks = listOf(
        Bookmark(
            id = 101,
            rawUrl = "https://github.com/SmartToolFactory/Compose-Colorful-Sliders",
            title = "GitHub - SmartToolFactory/Compose-Colorful-Sliders: 🚀🌈 " +
                "😍 Colorful Sliders written with Jetpack Compose that enliven default " +
                "sliders with track and thumb dimensions, and gradient colors, borders, " +
                "labels on top or at the bottom move with thumb and ColorfulIconSlider " +
                "that can display emoji or any Composable as thumb"
        ),
        Bookmark(id = 102, rawUrl = "https://booking.qatarairways.com/", title = "Access Denied"),
        Bookmark(id = 103, rawUrl = "https://tk.rhys.dev/"),
        Bookmark(
            id = 104,
            rawUrl = "https://goldsborough.me/rust/web/tutorial/",
            title = "Writing a Microservice in Rust"
        ),
        Bookmark(
            id = 105,
            rawUrl = "https://medium.com/@saschagrunert/lessons-learned",
            title = "Lessons learned on writing web applications completely in Rust"
        ),
        Bookmark(
            id = 106,
            rawUrl = "https://linuxjournal.com/content/getting-started-rust",
            title = "Getting Started with Rust: Working with Files and Doing File I/O | " +
                "Linux Journal"
        )
    ) + filler(from = 107, count = 11)

    private fun filler(from: Long, count: Int): List<Bookmark> = (0 until count).map {
        Bookmark(
            id = from + it,
            rawUrl = "https://example.com/page-${from + it}",
            title = "Saved page ${from + it}"
        )
    }

    /** Folders inside the app frame: the screen over the bottom bar. */
    @Composable
    private fun Frame(state: FolderListUi) {
        Column(Modifier.fillMaxSize().background(tasselColors().ground)) {
            Column(Modifier.weight(1f)) { FolderScreenContent(state = state) }
            BottomNavButton(ToggleButtonState.FOLDERS, onRecents = {}, onFolders = {})
        }
    }

    private val homeState = FolderListUi(
        path = listOf(home),
        rows = homeFolders,
        bookmarks = homeBookmarks
    )

    @Test
    fun foldersLight() {
        captureRoboImage("src/test/screenshots/folders_light.png") {
            TasselTheme(darkTheme = false) { Frame(homeState) }
        }
    }

    @Test
    fun foldersDark() {
        captureRoboImage("src/test/screenshots/folders_dark.png") {
            TasselTheme(darkTheme = true) { Frame(homeState) }
        }
    }

    @Test
    fun foldersWorstLight() {
        val state = FolderListUi(
            path = articlesPath,
            rows = articlesFolders,
            bookmarks = articlesBookmarks
        )
        captureRoboImage("src/test/screenshots/folders_worst_light.png") {
            TasselTheme(darkTheme = false) { Frame(state) }
        }
    }

    @Test
    fun foldersEmptyLight() {
        val state = FolderListUi(
            path = listOf(home, FolderCrumb(2, "Work"), FolderCrumb(3, "Reading"))
        )
        captureRoboImage("src/test/screenshots/folders_empty_light.png") {
            TasselTheme(darkTheme = false) { Frame(state) }
        }
    }

    @Test
    fun foldersLoadingLight() {
        captureRoboImage("src/test/screenshots/folders_loading_light.png") {
            TasselTheme(darkTheme = false) {
                Frame(FolderListUi(path = listOf(home), loading = true))
            }
        }
    }
}

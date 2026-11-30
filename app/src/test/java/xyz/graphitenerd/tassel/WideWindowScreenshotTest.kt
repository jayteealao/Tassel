package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.navigation.FolderPane
import xyz.graphitenerd.tassel.navigation.FolderPanesLayout
import xyz.graphitenerd.tassel.screens.folders.FolderListUi
import xyz.graphitenerd.tassel.screens.folders.FolderScreenContent
import xyz.graphitenerd.tassel.ui.BottomNavButton
import xyz.graphitenerd.tassel.ui.NavRail
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.folderRows
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * Folders on the inner display of a foldable, against the goldens: Programming's folders beside
 * Rust's bookmarks, with the bottom bar at the foot of the folder list or the rail at the start
 * edge, in both themes.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = "w852dp-h883dp-390dpi")
class WideWindowScreenshotTest {

    private val home = FolderCrumb(1, "Home")
    private val programming = FolderCrumb(10, "Programming")
    private val rust = FolderCrumb(25, "Rust")

    /** The folders of Programming, as the approved page lists them. */
    private val programmingState = FolderListUi(
        path = listOf(home, programming),
        rows = folderRows(
            listOf(
                FolderSummary(21, "Python", 10, 21, 3),
                FolderSummary(22, "javascript", 10, 16, 5),
                FolderSummary(23, "Html & Css", 10, 15, 1),
                FolderSummary(24, "ux design", 10, 15, 0),
                FolderSummary(26, "cs50", 10, 10, 2),
                FolderSummary(25, "Rust", 10, 26, 1),
                FolderSummary(27, "Android", 10, 5, 1),
                FolderSummary(28, "scheme", 10, 5, 0)
            )
        )
    )

    /** The first eight bookmarks of Rust, then the rest of its 26 below the fold. */
    private val rustState = FolderListUi(
        path = listOf(home, programming, rust),
        bookmarks = listOf(
            Bookmark(
                id = 201,
                rawUrl = "https://readrust.net/getting-started",
                title = "Getting Started – Read Rust"
            ),
            Bookmark(id = 202, rawUrl = "https://cheats.rs/", title = "Rust Language Cheat Sheet"),
            Bookmark(
                id = 203,
                rawUrl = "https://naftuli.wtf/2019/rust-the-hard-parts/",
                title = "Rust: The Hard Parts - Part One · naftuli.wtf"
            ),
            Bookmark(
                id = 204,
                rawUrl = "https://github.com/ctjhoa/rust-learning",
                title = "GitHub - ctjhoa/rust-learning: A bunch of links to blog posts, " +
                    "articles, videos, etc for learning Rust"
            ),
            Bookmark(
                id = 205,
                rawUrl = "https://www.bittorrent.org/beps/bep_0003.html",
                title = "bep_0003.rst_post"
            ),
            Bookmark(
                id = 206,
                rawUrl = "https://ricardomartins.cc/2016/08/03/convenient_and_idiomatic_conversions_in_rust",
                title = "Convenient and idiomatic conversions in Rust"
            ),
            Bookmark(
                id = 207,
                rawUrl = "https://github.com/dtolnay/proc-macro-workshop",
                title = "GitHub - dtolnay/proc-macro-workshop: Learn to write Rust procedural " +
                    "macros  [Rust Latam conference, Montevideo Uruguay, March 2019]"
            ),
            Bookmark(
                id = 208,
                rawUrl = "https://doc.rust-lang.org/reference/introduction.html",
                title = "Introduction - The Rust Reference"
            )
        ) + (209L..226L).map {
            Bookmark(id = it, rawUrl = "https://example.com/page-$it", title = "Saved page $it")
        }
    )

    /** Programming's folders with Rust open beside them; [footer] at the foot of the list. */
    @Composable
    private fun Panes(
        modifier: Modifier = Modifier,
        footer: @Composable () -> Unit = {},
        onOpenDrawer: (() -> Unit)? = {}
    ) {
        FolderPanesLayout(
            modifier = modifier,
            list = {
                FolderScreenContent(
                    state = programmingState,
                    pane = FolderPane.List(openFolderId = rust.id),
                    footer = footer,
                    onOpenDrawer = onOpenDrawer
                )
            },
            detail = { FolderScreenContent(state = rustState, pane = FolderPane.Detail) }
        )
    }

    /** The bar form: the bottom bar at the foot of the folder list pane only. */
    @Composable
    private fun BarForm() {
        Panes(
            modifier = Modifier.fillMaxSize().background(tasselColors().ground),
            footer = {
                BottomNavButton(ToggleButtonState.FOLDERS, onRecents = {}, onFolders = {})
            }
        )
    }

    /** The rail form: the rail at the start edge, the panes beside it. */
    @Composable
    private fun RailForm() {
        Row(Modifier.fillMaxSize().background(tasselColors().ground)) {
            NavRail(ToggleButtonState.FOLDERS, onRecents = {}, onFolders = {}, onSettings = {})
            Panes(modifier = Modifier.weight(1f), onOpenDrawer = null)
        }
    }

    @Test
    fun wideWindowLight() {
        captureRoboImage("src/test/screenshots/wide_window_light.png") {
            TasselTheme(darkTheme = false) { BarForm() }
        }
    }

    @Test
    fun wideWindowDark() {
        captureRoboImage("src/test/screenshots/wide_window_dark.png") {
            TasselTheme(darkTheme = true) { BarForm() }
        }
    }

    @Test
    fun wideWindowRailLight() {
        captureRoboImage("src/test/screenshots/wide_window_rail_light.png") {
            TasselTheme(darkTheme = false) { RailForm() }
        }
    }

    @Test
    fun wideWindowRailDark() {
        captureRoboImage("src/test/screenshots/wide_window_rail_dark.png") {
            TasselTheme(darkTheme = true) { RailForm() }
        }
    }
}

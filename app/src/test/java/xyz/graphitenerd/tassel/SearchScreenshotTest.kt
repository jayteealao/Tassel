package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.Modifier
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.model.SmartCollectionWithCount
import xyz.graphitenerd.tassel.screens.recents.RecentScreen
import xyz.graphitenerd.tassel.screens.recents.RecentScreenState
import xyz.graphitenerd.tassel.screens.recents.ScreenState
import xyz.graphitenerd.tassel.screens.recents.SearchResult
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.screens.recents.SearchStatus
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** Search with results and with no match, as the person sees it, against the recorded goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class SearchScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /**
     * Draws [content] and captures the window once it is idle. The search field takes focus in an
     * effect after the first frame; waiting for idle lets that focus show in every capture.
     */
    private fun capture(path: String, content: @Composable () -> Unit) {
        compose.setContent(content)
        compose.waitForIdle()
        onView(isRoot()).captureRoboImage(path)
    }

    private val chips = listOf(
        SmartCollectionWithCount(SmartCollection.ReadLater, 23),
        SmartCollectionWithCount(SmartCollection.RecentlyAdded, 12),
        SmartCollectionWithCount(SmartCollection.Favorites, 9)
    )

    private fun result(id: Long, url: String, title: String, folder: String) =
        SearchResult(Bookmark(id = id, rawUrl = url, title = title), folder)

    /** Fourteen "rust" results; the first eight fill the screen. */
    private val results = listOf(
        result(1, "https://readrust.net/getting-started", "Getting Started – Read Rust", "Rust"),
        result(2, "https://cheats.rs/", "Rust Language Cheat Sheet", "Rust"),
        result(
            3,
            "https://naftuli.wtf/2019/06/rust-the-hard-parts",
            "Rust: The Hard Parts - Part One · naftuli.wtf",
            "Rust"
        ),
        result(
            4,
            "https://github.com/ctjhoa/rust-learning",
            "GitHub - ctjhoa/rust-learning: A bunch of links to blog posts, articles, " +
                "videos, etc for learning Rust",
            "Rust / Articles"
        ),
        result(
            5,
            "https://goldsborough.me/rust/web/2018/02/01/microservice/",
            "Writing a Microservice in Rust",
            "Projects"
        ),
        result(
            6,
            "https://medium.com/@richardanaya/web-applications-in-rust",
            "Lessons learned on writing web applications completely in Rust",
            "Projects"
        ),
        result(
            7,
            "https://ricardomartins.cc/2016/08/03/convenient_and_idiomatic_conversions_in_rust",
            "Convenient and idiomatic conversions in Rust",
            "Rust"
        ),
        result(
            8,
            "https://doc.rust-lang.org/reference/introduction.html",
            "Introduction - The Rust Reference",
            "Home"
        ),
        result(9, "https://doc.rust-lang.org/book/", "The Rust Programming Language", "Rust"),
        result(10, "https://rust-unofficial.github.io/patterns/", "Rust Design Patterns", "Rust"),
        result(11, "https://tokio.rs/tokio/tutorial", "Tutorial | Tokio - Rust async", "Projects"),
        result(12, "https://serde.rs/", "Overview · Serde, for Rust", "Rust / Articles"),
        result(13, "https://www.rustadventure.dev/", "Rust Adventure", "Home"),
        result(14, "https://this-week-in-rust.org/", "This Week in Rust", "Rust / Articles")
    )

    @Composable
    private fun Frame(state: SearchScreenState) {
        Box(Modifier.fillMaxSize().background(tasselColors().ground)) {
            val loaded = LoadStates(
                refresh = LoadState.NotLoading(true),
                prepend = LoadState.NotLoading(true),
                append = LoadState.NotLoading(true)
            )
            val items = remember {
                MutableStateFlow(PagingData.from(emptyList<Bookmark>(), loaded))
            }.collectAsLazyPagingItems()
            RecentScreen(
                bookmarks = items,
                recentScreenState = RecentScreenState(screenState = ScreenState.SEARCH),
                searchScreenState = state,
                smartCollections = chips
            )
        }
    }

    private val rust = SearchScreenState(
        searchQuery = "rust",
        showSearchResults = true,
        results = results,
        resultsQuery = "rust",
        status = SearchStatus.Loaded
    )

    @Test
    fun searchLight() {
        capture("src/test/screenshots/search_light.png") {
            TasselTheme(darkTheme = false) { Frame(rust) }
        }
    }

    @Test
    fun searchDark() {
        capture("src/test/screenshots/search_dark.png") {
            TasselTheme(darkTheme = true) { Frame(rust) }
        }
    }

    @Test
    fun searchEmptyLight() {
        val empty = SearchScreenState(
            searchQuery = "rsut",
            showSearchResults = true,
            resultsQuery = "rsut",
            status = SearchStatus.Loaded
        )
        capture("src/test/screenshots/search_empty_light.png") {
            TasselTheme(darkTheme = false) { Frame(empty) }
        }
    }
}

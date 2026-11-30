package xyz.graphitenerd.tassel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.bookmarkHost
import xyz.graphitenerd.tassel.ui.bookmarkRowTitle

/** The words a bookmark row shows: its title, or its host when it has none. */
class BookmarkRowTextTest {

    @Test
    fun aTitledBookmarkShowsItsTitle() {
        val title = bookmarkRowTitle(Bookmark(rawUrl = "https://example.com/a", title = "A page"))
        assertEquals("A page", title.text)
        assertFalse(title.isFallback)
    }

    @Test
    fun aBookmarkWithoutTitleShowsItsHostAndPath() {
        val title = bookmarkRowTitle(Bookmark(rawUrl = "https://www.example.com/a/b?c=d"))
        assertEquals("example.com/a/b", title.text)
        assertTrue(title.isFallback)
    }

    @Test
    fun aBlankTitleCountsAsMissing() {
        val title = bookmarkRowTitle(Bookmark(rawUrl = "https://kotlinlang.org/docs", title = "   "))
        assertEquals("kotlinlang.org/docs", title.text)
        assertTrue(title.isFallback)
    }

    @Test
    fun theHostDropsWwwAndKeepsSubdomains() {
        assertEquals("example.com", bookmarkHost(Bookmark(rawUrl = "https://www.example.com/")))
        assertEquals("blog.example.com", bookmarkHost(Bookmark(rawUrl = "http://blog.example.com/x")))
    }

    @Test
    fun aLinkWithoutSchemeStillGivesItsHost() {
        assertEquals("news.ycombinator.com", bookmarkHost(Bookmark(rawUrl = "news.ycombinator.com/item?id=1")))
    }

    @Test
    fun theResolvedUrlWinsOverTheSharedText() {
        val bookmark = Bookmark(rawUrl = "https://t.co/abc", url = "https://www.nytimes.com/2026/story")
        assertEquals("nytimes.com", bookmarkHost(bookmark))
    }

    @Test
    fun textThatIsNoLinkComesBackAsItIs() {
        assertEquals("not a link", bookmarkHost(Bookmark(rawUrl = "  not a link  ")))
    }

    @Test
    fun anUntitledHomePageShowsItsHostAlone() {
        assertEquals("example.com", bookmarkRowTitle(Bookmark(rawUrl = "https://www.example.com/")).text)
    }
}

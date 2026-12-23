package xyz.graphitenerd.tassel

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.ui.search.folderPathLabels
import xyz.graphitenerd.tassel.ui.search.highlightMatches
import xyz.graphitenerd.tassel.ui.search.matchRanges
import xyz.graphitenerd.tassel.ui.search.resultCountLine
import xyz.graphitenerd.tassel.ui.search.searchTerms

/** The words search marks in a result, the folder it names, and the count line above the results. */
class SearchTextTest {

    @Test
    fun a_term_is_found_in_any_case() {
        assertEquals(listOf(5..8), matchRanges("Read Rust", "rust"))
    }

    @Test
    fun a_term_is_found_inside_a_host() {
        assertEquals(listOf(4..7), matchRanges("readrust.net", "rust"))
    }

    @Test
    fun each_term_of_the_query_is_found() {
        assertEquals(listOf("rust", "lang"), searchTerms("  rust   lang "))
        assertEquals(listOf(0..3, 5..8), matchRanges("Rust lang book", "rust lang"))
    }

    @Test
    fun overlapping_and_repeated_matches_merge() {
        // "rus" and "ust" overlap inside "rust"; "rust" twice gives two ranges.
        assertEquals(listOf(0..3), matchRanges("rust", "rus ust"))
        assertEquals(listOf(0..3, 5..8), matchRanges("rust rust", "rust"))
    }

    @Test
    fun a_blank_query_marks_nothing() {
        assertTrue(matchRanges("Read Rust", "   ").isEmpty())
        val text = highlightMatches("Read Rust", "")
        assertEquals("Read Rust", text.text)
        assertTrue(text.spanStyles.isEmpty())
    }

    @Test
    fun a_match_is_black_and_underlined() {
        val text = highlightMatches("Getting Started – Read Rust", "rust")
        val span = text.spanStyles.single()
        assertEquals("Rust", text.text.substring(span.start, span.end))
        assertEquals(FontWeight.Black, span.item.fontWeight)
        assertEquals(TextDecoration.Underline, span.item.textDecoration)
    }

    @Test
    fun a_folder_reads_as_its_path_below_home() {
        val labels = folderPathLabels(
            listOf(
                BookmarkFolder(id = 1, name = "HOME", parentId = null),
                BookmarkFolder(id = 2, name = "Rust", parentId = 1),
                BookmarkFolder(id = 3, name = "Articles", parentId = 2),
                BookmarkFolder(id = 4, name = "undefined", parentId = 1),
                BookmarkFolder(id = 5, name = "Orphan", parentId = 99)
            )
        )
        assertEquals("Home", labels[1])
        assertEquals("Rust", labels[2])
        assertEquals("Rust / Articles", labels[3])
        assertEquals("Untitled folder", labels[4])
        assertEquals("Orphan", labels[5])
    }

    @Test
    fun a_loop_in_the_folder_tree_ends_the_walk() {
        val labels = folderPathLabels(
            listOf(
                BookmarkFolder(id = 7, name = "A", parentId = 8),
                BookmarkFolder(id = 8, name = "B", parentId = 7)
            )
        )
        assertEquals("B / A", labels[7])
        assertEquals("A / B", labels[8])
        assertEquals("Home", labels[1])
    }

    @Test
    fun the_count_line_says_one_or_many() {
        assertEquals("1 bookmark · titles, links and descriptions", resultCountLine(1, "rust"))
        assertEquals("14 bookmarks · titles, links and descriptions", resultCountLine(14, "rust"))
        assertEquals(
            "The first 200 bookmarks · titles, links and descriptions",
            resultCountLine(200, "rust")
        )
        assertEquals("Search titles, links and descriptions", resultCountLine(200, query = " "))
    }
}

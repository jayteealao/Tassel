package xyz.graphitenerd.tassel.ui.search

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import xyz.graphitenerd.tassel.data.repository.SEARCH_RESULT_LIMIT
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy

/** The words of [query], split on white space, with no blank ones. */
internal fun searchTerms(query: String): List<String> =
    query.split(WHITESPACE).filter { it.isNotBlank() }

private val WHITESPACE = Regex("\\s+")

/**
 * Where each term of [query] occurs in [text], in any case, sorted, with overlapping and
 * touching ranges merged into one.
 */
internal fun matchRanges(text: String, query: String): List<IntRange> {
    val found = searchTerms(query).flatMap { term ->
        generateSequence(text.indexOf(term, ignoreCase = true)) { from ->
            text.indexOf(term, startIndex = from + 1, ignoreCase = true)
        }.takeWhile { it >= 0 }
            .map { it until it + term.length }
            .toList()
    }.sortedBy { it.first }
    return found.fold(mutableListOf()) { merged, range ->
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged += range
        }
        merged
    }
}

/** The style of a matched word: the heaviest weight and an underline, so it never rests on colour. */
internal val MatchStyle = SpanStyle(
    fontWeight = FontWeight.Black,
    textDecoration = TextDecoration.Underline
)

/** [text] with every match of [query] in [MatchStyle]; plain text for a blank query. */
internal fun highlightMatches(text: String, query: String): AnnotatedString = buildAnnotatedString {
    append(text)
    matchRanges(text, query).forEach { addStyle(MatchStyle, it.first, it.last + 1) }
}

/**
 * The place of each folder as a person reads it: "Home" for the root, and for any other folder
 * its names from the first level below Home down to it, joined with " / " ("Rust / Articles").
 * A missing parent or a loop in the tree ends the walk.
 */
internal fun folderPathLabels(folders: List<BookmarkFolder>): Map<Long, String> {
    val byId = folders.associateBy { it.id }
    val labels = folders.associate { folder ->
        val names = mutableListOf<String>()
        val seen = mutableSetOf<Long>()
        var current: BookmarkFolder? = folder
        while (current != null && current.id != HOME_FOLDER_ID && seen.add(current.id)) {
            names += FolderSheetCopy.displayName(current.id, current.name)
            current = current.parentId?.let { byId[it] }
        }
        val label = if (names.isEmpty()) {
            FolderSheetCopy.HOME
        } else {
            names.reversed().joinToString(" / ")
        }
        folder.id to label
    }
    return labels + (HOME_FOLDER_ID to FolderSheetCopy.HOME)
}

/**
 * The line above the results: "1 bookmark · titles, links and descriptions". Search reads the
 * description and the whole link as well, so a result may match where the row shows no mark.
 * Before anything is typed the list is not a result, so the line says what search reads instead.
 */
internal fun resultCountLine(count: Int, query: String): String = when {
    query.isBlank() -> "Search titles, links and descriptions"
    count >= SEARCH_RESULT_LIMIT -> "The first $SEARCH_RESULT_LIMIT bookmarks$SEARCHES"
    count == 1 -> "1 bookmark$SEARCHES"
    else -> "$count bookmarks$SEARCHES"
}

/** What search reads, after the count of results. */
private const val SEARCHES = " · titles, links and descriptions"

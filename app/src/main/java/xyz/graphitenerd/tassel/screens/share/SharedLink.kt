package xyz.graphitenerd.tassel.screens.share

import xyz.graphitenerd.tassel.screens.create.LinkCheck
import xyz.graphitenerd.tassel.screens.create.checkLink

/** How many characters of shared text the no-link card quotes before it cuts with an ellipsis. */
const val SHARED_TEXT_PREVIEW = 80

/** The punctuation that wraps a link in prose, trimmed from both ends of each word. */
private const val WRAPPING = "()[]<>\"'“”‘’.,;:!?"

private val WEB_SCHEME = Regex("^https?://", RegexOption.IGNORE_CASE)

/**
 * The web link in what another app shared, or null when there is none.
 *
 * A [data] URI (a link opened with Tassel) wins. Otherwise the first word of [text] that starts
 * with `http://` or `https://` and is a web link gives the link; a word without a scheme, such as
 * `ardia.dev`, counts only when it is the whole text, so prose like "e.g. later" is not a link.
 */
fun findSharedLink(text: String?, data: String? = null): String? {
    data?.let { uri -> (checkLink(uri) as? LinkCheck.Valid)?.let { return it.url } }
    val words = text.orEmpty().split(Regex("\\s+"))
        .map { it.trim { c -> c in WRAPPING } }
        .filter { it.isNotEmpty() }
    words.firstOrNull { WEB_SCHEME.containsMatchIn(it) && checkLink(it) is LinkCheck.Valid }
        ?.let { return (checkLink(it) as LinkCheck.Valid).url }
    val only = words.singleOrNull() ?: return null
    return (checkLink(only) as? LinkCheck.Valid)?.url
}

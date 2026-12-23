package xyz.graphitenerd.tassel.screens.create

import java.net.URI

/** What the text in the Link field is: nothing yet, a web link Tassel can save, or not a link. */
sealed interface LinkCheck {
    data object Empty : LinkCheck

    /** A web link; [url] is the text with `https://` added when it had no scheme. */
    data class Valid(val url: String) : LinkCheck

    data object Invalid : LinkCheck
}

/** The Link field's error when its text is not a web link. */
const val LINK_ERROR = "That isn’t a web link. Check for a typo, like a space instead of a dot."

private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

/**
 * Checks the text of the Link field. Blank is [LinkCheck.Empty]. A link is [LinkCheck.Valid] when
 * it has no spaces, its scheme is http or https (a missing scheme becomes https) and its host has a
 * dot with no empty part, like `ardia.dev`; anything else is [LinkCheck.Invalid].
 */
fun checkLink(text: String): LinkCheck {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return LinkCheck.Empty
    if (trimmed.any { it.isWhitespace() }) return LinkCheck.Invalid
    val url = if (SCHEME.containsMatchIn(trimmed)) trimmed else "https://$trimmed"
    val uri = runCatching { URI(url) }.getOrNull() ?: return LinkCheck.Invalid
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return LinkCheck.Invalid
    val host = uri.host ?: return LinkCheck.Invalid
    val labels = host.split('.')
    if (labels.size < 2 || labels.any { it.isEmpty() }) return LinkCheck.Invalid
    return LinkCheck.Valid(url)
}

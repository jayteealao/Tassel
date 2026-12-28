package xyz.graphitenerd.tassel.screens.share

import android.util.Log
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange

/** How long a page may take to give its preview: then the share card shows "Preview unavailable". */
const val PREVIEW_TIMEOUT_MS = 10_000L

/**
 * Gives a bookmark what its page says, after it was stored. The share card and the form of Add both
 * save first and then use this, in the app's scope, so that it goes on when they are closed.
 */
class PageDetails @Inject constructor(
    private val bookmarks: IBookmarkRepository,
    private val previewer: LinkPreviewer
) {
    /** How long [of] waits for a page. */
    internal var limit = PREVIEW_TIMEOUT_MS

    /** What the page of [link] says; null when it gave nothing, failed or took too long. */
    suspend fun of(link: String): LinkPreview? = try {
        withTimeoutOrNull(limit) { previewer.preview(link) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The kind alone: the message can hold the link.
        Log.w("PageDetails", "A page gave no preview: ${e.javaClass.simpleName}")
        null
    }

    /**
     * Fills in [page] where the bookmark that was stored as [saved] has nothing yet, so a title that
     * a person gave it since stays. Returns the bookmark before and after, or null when it is gone:
     * deleted, or replaced by a sign-in. With another link since, it is left alone too.
     */
    suspend fun fillIn(saved: Bookmark, page: LinkPreview): BookmarkChange? =
        bookmarks.fillIn(saved.id) { now ->
            when {
                now.rawUrl != saved.rawUrl -> now
                // A person took the title away: it stays away.
                !saved.title.isNullOrBlank() -> now.filledFrom(page).copy(title = now.title)
                else -> now.filledFrom(page)
            }
        }
}

/** This bookmark with what [page] says in the fields that have nothing yet. */
fun Bookmark.filledFrom(page: LinkPreview): Bookmark = copy(
    // Until the page is read, the address is the link itself.
    url = url?.takeIf { it.isNotBlank() && it != rawUrl } ?: page.url ?: url,
    title = title.or(page.title),
    desc = desc.or(page.description),
    favIcon = favIcon.or(page.favicon),
    imageUrl = imageUrl.or(page.thumbnail),
    name = name.or(page.name),
    mediaType = mediaType.or(page.mediaType)
)

private fun String?.or(other: String?): String? = if (isNullOrBlank()) other ?: this else this

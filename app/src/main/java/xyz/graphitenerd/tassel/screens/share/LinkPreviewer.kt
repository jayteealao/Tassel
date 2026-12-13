package xyz.graphitenerd.tassel.screens.share

import javax.inject.Inject
import me.saket.unfurl.Unfurler
import xyz.graphitenerd.tassel.utils.OpenGraphunfurlExtension
import xyz.graphitenerd.tassel.utils.ogExtra

/** What a web page says about itself: the fields a saved bookmark takes from its preview. */
data class LinkPreview(
    val url: String?,
    val title: String?,
    val description: String?,
    val favicon: String?,
    val thumbnail: String?,
    val name: String?,
    val mediaType: String?
)

/** Fetches the preview of a web link; null when the page gave none or could not be reached. */
fun interface LinkPreviewer {
    suspend fun preview(url: String): LinkPreview?
}

/** The preview read from the page's HTML and Open Graph tags. It fails closed, with null. */
class UnfurlLinkPreviewer @Inject constructor() : LinkPreviewer {
    private val unfurler = Unfurler(extensions = listOf(OpenGraphunfurlExtension()))

    override suspend fun preview(url: String): LinkPreview? {
        val result = unfurler.unfurl(url) ?: return null
        val extra = result.ogExtra()
        return LinkPreview(
            url = result.url.toString(),
            title = result.title,
            description = result.description,
            favicon = result.favicon?.toString(),
            thumbnail = result.thumbnail?.toString(),
            name = extra?.name,
            mediaType = extra?.mediaType
        )
    }
}

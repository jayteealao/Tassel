package xyz.graphitenerd.tassel.screens.share

import javax.inject.Inject
import xyz.graphitenerd.tassel.utils.PageUnfurler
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
class UnfurlLinkPreviewer internal constructor(private val unfurler: PageUnfurler) : LinkPreviewer {
    @Inject
    constructor() : this(PageUnfurler())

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

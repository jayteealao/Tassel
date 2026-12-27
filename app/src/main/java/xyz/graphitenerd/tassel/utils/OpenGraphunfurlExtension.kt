package xyz.graphitenerd.tassel.utils

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.saket.unfurl.UnfurlResult
import me.saket.unfurl.extension.HtmlMetadataUnfurlerExtension
import me.saket.unfurl.extension.UnfurlerScope
import okhttp3.HttpUrl
import org.jsoup.nodes.Document as JsoupDocument

/**
 * Adds the site name and the media type to the preview of the library, from the same download.
 * It reads the whole page: with the library's own limit of 32 KB, a page that names its type
 * later would lose it, and the Videos collection filters on that type.
 */
class OpenGraphunfurlExtension : HtmlMetadataUnfurlerExtension(htmlByteLimit = WHOLE_PAGE) {
    override suspend fun UnfurlerScope.unfurl(url: HttpUrl): UnfurlResult? =
        withContext(Dispatchers.IO) {
            val html = downloadHtml(url) ?: return@withContext null
            val page = extractMetadata(html) ?: return@withContext null
            UnfurlResult(
                url = page.url,
                title = page.title,
                description = page.description,
                favicon = page.favicon,
                thumbnail = page.thumbnail,
                extras = mapOf(
                    OGExtra::class to OGExtra(
                        name = parseName(html),
                        mediaType = parseMediaType(html),
                    )
                )
            )
        }

    private fun metaTag(document: JsoupDocument, attr: String): String? {
        return listOf(
            document.select("meta[name=$attr]"),
            document.select("meta[property=$attr]"),
        ).firstNotNullOfOrNull {
            it.attr("content").nullIfBlank()
        }
    }

    private fun parseName(document: JsoupDocument): String? {
        val linkName = metaTag(document, "og:site_name")
            ?: metaTag(document, "twitter:site")
            ?: metaTag(document, "application-name")

        if (linkName == null) {
            Log.d("OpenGraphUnfurlExtension", "No name found")
        }

        return linkName
    }

    private fun parseMediaType(document: JsoupDocument): String? {
        val linkMediaType = metaTag(document, "og:type")
            ?: metaTag(document, "twitter:card")

        if (linkMediaType == null) {
            Log.d("OpenGraphUnfurlExtension", "No media type found")
        }

        return linkMediaType
    }

    private fun String.nullIfBlank(): String? {
        return ifBlank { null }
    }
}

/** The last byte that the request for a page asks for: more than any page has. */
private const val WHOLE_PAGE = 2_147_483_647L

data class OGExtra(
    val name: String?,
    val mediaType: String?,
)

fun UnfurlResult.ogExtra(): OGExtra? {
    return extra(OGExtra::class)
}
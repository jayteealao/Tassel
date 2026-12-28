package xyz.graphitenerd.tassel.utils

import android.util.Log
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.saket.unfurl.UnfurlLogger
import me.saket.unfurl.UnfurlResult
import me.saket.unfurl.Unfurler
import me.saket.unfurl.defaultOkHttpClient
import me.saket.unfurl.extension.HtmlMetadataUnfurlerExtension
import me.saket.unfurl.extension.UnfurlerScope
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.jsoup.nodes.Document as JsoupDocument

/**
 * Fetches the previews of pages, with one request for each link. A link that gives no preview gives
 * null. The answer is kept, that one too, so the same unfurler does not ask for the link again. Only
 * a fetch that was cancelled or took too long is no answer: the next one asks again.
 *
 * It has no time limit of its own: the caller sets one, with a cancel. A limit of the client that
 * ended the fetch at the same moment would look like an answer of the page.
 *
 * @param client Makes the requests; a test watches them with one of its own
 * @param dispatcher Where the pages are read
 */
class PageUnfurler(
    client: OkHttpClient = Unfurler.defaultOkHttpClient(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : Unfurler {
    private val httpClient = client.newBuilder()
        .connectTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .addInterceptor(htmlOnly)
        .build()

    @Volatile
    private var unfurler = newUnfurler()

    private fun newUnfurler() = Unfurler(
        extensions = listOf(OpenGraphunfurlExtension(dispatcher)),
        httpClient = httpClient,
        // The one that it takes by itself prints the whole link, which Android puts in the log.
        logger = UnfurlLogger.noOp()
    )

    override suspend fun unfurl(url: String): UnfurlResult? {
        val result = unfurler.unfurl(url)
        // The extension always gives a result, so this one was cut off. The library has noted that as
        // the answer for the link, and has no way to forget it.
        if (result == null) unfurler = newUnfurler()
        return result?.takeIf { it.extra(NoPreview::class) == null }
    }
}

/**
 * Hangs up on an answer that is no HTML page. Closing the answer is not enough: OkHttp then reads
 * on for up to 100 ms, to use the connection again.
 */
private val htmlOnly = Interceptor { chain ->
    val response = chain.proceed(chain.request())
    val type = response.body?.contentType()
    if (type?.type != "text" || type.subtype != "html") {
        chain.call().cancel()
        response.close()
        throw IOException("Not an HTML page: $type")
    }
    response
}

/**
 * Marks the result of a link that gives no preview. Without a result from this extension the
 * library tries its own, which it always adds last and which asks for the page again.
 */
private object NoPreview

/**
 * Adds the site name and the media type to the preview of the library, from the same download.
 * It reads the whole page: with the library's own limit of 32 KB, a page that names its type
 * later would lose it, and the Videos collection filters on that type.
 */
private class OpenGraphunfurlExtension(private val dispatcher: CoroutineDispatcher) :
    HtmlMetadataUnfurlerExtension(htmlByteLimit = WHOLE_PAGE) {
    override suspend fun UnfurlerScope.unfurl(url: HttpUrl): UnfurlResult =
        withContext(dispatcher) {
            val html = downloadUntilCancelled(url) ?: return@withContext noPreview(url)
            val page = extractMetadata(html) ?: return@withContext noPreview(url)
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

    /**
     * As [downloadHtml], but a cancel ends it at any time. That one hears of a cancel only until the
     * headers are in: then it reads the page in one blocking call, which ends when the request does.
     */
    private suspend fun UnfurlerScope.downloadUntilCancelled(url: HttpUrl): JsoupDocument? {
        val library = this
        val request = AtomicReference<Call?>()
        val answer = AtomicReference<Response?>()
        val scope = object : UnfurlerScope {
            override val logger: UnfurlLogger = library.logger
            override val httpClient: OkHttpClient = library.httpClient.newBuilder()
                .addInterceptor { chain ->
                    request.set(chain.call())
                    chain.proceed(chain.request()).also(answer::set)
                }.build()
        }
        return coroutineScope {
            // At once, so that no cancel comes before it.
            val ending = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    request.get()?.cancel()
                }
            }
            try {
                scope.downloadHtml(url)
            } finally {
                // A cancel just after the answer came: the library drops that one without closing
                // it, and `ending` may not have run yet.
                if (!isActive) {
                    request.get()?.cancel()
                    answer.get()?.close()
                }
                request.set(null)
                ending.cancel()
            }
        }
    }

    private fun noPreview(url: HttpUrl) = UnfurlResult(
        url = url,
        title = null,
        description = null,
        favicon = null,
        thumbnail = null,
        extras = mapOf(NoPreview::class to NoPreview)
    )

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
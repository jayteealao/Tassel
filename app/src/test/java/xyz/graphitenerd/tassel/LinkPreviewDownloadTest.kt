package xyz.graphitenerd.tassel

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.PrintStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.charset.Charset
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import me.saket.unfurl.Unfurler
import me.saket.unfurl.defaultOkHttpClient
import okhttp3.Call
import okhttp3.Connection
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.screens.share.LinkPreview
import xyz.graphitenerd.tassel.screens.share.PREVIEW_TIMEOUT_MS
import xyz.graphitenerd.tassel.screens.share.PageDetails
import xyz.graphitenerd.tassel.screens.share.UnfurlLinkPreviewer
import xyz.graphitenerd.tassel.utils.PageUnfurler

/**
 * One preview downloads its page once, all of it, and every field comes from that one download.
 * The pages are made up and come from a server in the test, which counts requests and bytes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class LinkPreviewDownloadTest {

    private val server = PageServer()

    @After
    fun stop() = server.close()

    private fun preview(path: String): LinkPreview? = runBlocking(Dispatchers.IO) {
        withTimeout(30_000) { UnfurlLinkPreviewer().preview(server.url(path)) }
    }

    @Test
    fun aLargePageIsDownloadedOnceAndGivesEveryField() {
        val page = page(head = ALL_TAGS, padding = 600_000)
        server.html("/article", page)

        val preview = preview("/article")

        assertEquals(
            LinkPreview(
                url = server.url("/article"),
                title = "A made-up article",
                description = "What it says",
                favicon = server.url("/icon-180.png"),
                thumbnail = server.url("/picture.jpg"),
                name = "Made-up News",
                mediaType = "article"
            ),
            preview
        )
        assertEquals(listOf("/article"), server.requests)
        assertEquals(page.length.toLong(), server.bytesSent)
    }

    @Test
    fun tagsAfterTheFirst32KilobytesCountOnAServerThatSendsParts() {
        val page = page(head = "<!--${"x".repeat(100_000)}-->$ALL_TAGS")
        server.html("/late", page, ranges = Ranges.HONOURED)

        val preview = preview("/late")

        assertEquals("A made-up article", preview?.title)
        assertEquals("What it says", preview?.description)
        assertEquals(server.url("/picture.jpg"), preview?.thumbnail)
        assertEquals("Made-up News", preview?.name)
        assertEquals("article", preview?.mediaType)
        assertEquals(listOf("/late"), server.requests)
        assertEquals(page.length.toLong(), server.bytesSent)
    }

    @Test
    fun aServerThatRefusesAnInvalidRangeGivesTheNameAndTheTypeToo() {
        server.html("/strict", page(head = ALL_TAGS), ranges = Ranges.STRICT)

        val preview = preview("/strict")

        assertEquals("A made-up article", preview?.title)
        assertEquals("Made-up News", preview?.name)
        assertEquals("article", preview?.mediaType)
        assertEquals(listOf("/strict"), server.requests)
    }

    @Test
    fun aRedirectIsFollowedOnceAndItsTargetIsThePage() {
        server.redirect("/short", "/deep/article")
        server.html(
            "/deep/article",
            page(head = """<title>The target</title><meta property="og:image" content="picture.jpg">""")
        )

        val preview = preview("/short")

        assertEquals(server.url("/deep/article"), preview?.url)
        assertEquals("The target", preview?.title)
        assertEquals(server.url("/deep/picture.jpg"), preview?.thumbnail)
        assertEquals(listOf("/short", "/deep/article"), server.requests)
    }

    @Test
    fun aPageWithoutTagsGivesItsTitleAndNothingMadeUp() {
        server.html("/plain", page(head = "<title>Only a title</title>"))
        server.html("/bare", "<p>No head at all</p>")

        val plain = preview("/plain")
        assertEquals("Only a title", plain?.title)
        assertNull(plain?.description)
        assertNull(plain?.thumbnail)
        assertNull(plain?.name)
        assertNull(plain?.mediaType)
        // The library guesses the usual place, and leaves the port out.
        assertEquals("http://127.0.0.1/favicon.ico", plain?.favicon)

        val bare = preview("/bare")
        assertEquals(server.url("/bare"), bare?.url)
        assertNull(bare?.title)
        assertEquals(listOf("/plain", "/bare"), server.requests)
    }

    @Test
    fun aPageThatIsNotHtmlOrFailsGivesNoPreview() {
        server.answer("/file.pdf", "application/pdf") { "%PDF".toByteArray() }
        server.answer("/picture.png", "image/png") { "PNG".toByteArray() }
        server.breakOff("/broken")

        assertNull(preview("/file.pdf"))
        assertNull(preview("/picture.png"))
        assertNull(preview("/broken"))
        assertEquals(listOf("/file.pdf", "/picture.png", "/broken"), server.requests)
    }

    @Test
    fun aLinkThatGaveNoPreviewIsNotAskedForAgainByTheSamePreviewer() {
        server.answer("/file.pdf", "application/pdf") { "%PDF".toByteArray() }
        val previewer = UnfurlLinkPreviewer()

        runBlocking(Dispatchers.IO) {
            repeat(2) { assertNull(previewer.preview(server.url("/file.pdf"))) }
        }

        assertEquals(listOf("/file.pdf"), server.requests)
    }

    @Test
    fun theBodyOfAFileThatIsNotHtmlIsNotRead() {
        server.answer("/one.pdf", "application/pdf") { "%PDF".toByteArray() }
        server.answer("/two.pdf", "application/pdf") { "%PDF".toByteArray() }
        val previewer = UnfurlLinkPreviewer()

        runBlocking(Dispatchers.IO) {
            assertNull(previewer.preview(server.url("/one.pdf")))
            assertNull(previewer.preview(server.url("/two.pdf")))
        }

        // OkHttp uses a connection again only when it has read the body before to its end.
        assertEquals("connections", 2, server.clientPorts.size)
    }

    @Test
    fun theAddFormAsksOnceForAFileAndShowsThePlainRow() {
        server.answer("/file.pdf", "application/pdf") { "%PDF".toByteArray() }
        val link = server.url("/file.pdf")
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java
        ).build()
        try {
            val scope = CoroutineScope(Dispatchers.IO)
            val form = bookmarkForm(
                signedOutBookmarks(db, scope),
                FolderRepository(db.folderDao(), signedOutSync(db, scope)),
                Dispatchers.IO,
                previewer = UnfurlLinkPreviewer()
            )
            form.fetchMetadataForUrl(link)
            val row = runBlocking { withTimeout(30_000) { form.bookmarkStateFlow.filterNotNull().first() } }

            assertEquals(link, row.rawUrl)
            assertNull(row.title)
            assertNull(row.favIcon)
            assertEquals(listOf("/file.pdf"), server.requests)
        } finally {
            db.close()
        }
    }

    @Test
    fun aPageInAnotherCharsetKeepsItsLetters() {
        val head = """<meta charset="ISO-8859-1"><title>Crème brûlée</title>
            <meta property="og:site_name" content="Pâtisserie">"""
        server.html("/latin", page(head), charset = Charsets.ISO_8859_1)

        val preview = preview("/latin")

        assertEquals("Crème brûlée", preview?.title)
        assertEquals("Pâtisserie", preview?.name)
    }

    /** As when a form has another link typed for a moment, or a page is slow once. */
    @Test
    fun aPreviewThatWasCutOffIsAskedForAgain() {
        val release = CountDownLatch(1)
        val asked = CountDownLatch(1)
        var answers = 0
        server.answer("/slow", "text/html") {
            asked.countDown()
            if (answers++ == 0) release.await(20, TimeUnit.SECONDS)
            page(ALL_TAGS).toByteArray()
        }
        val previewer = UnfurlLinkPreviewer()
        try {
            runBlocking(Dispatchers.IO) {
                val first = async { previewer.preview(server.url("/slow")) }
                assertTrue(asked.await(10, TimeUnit.SECONDS))
                first.cancelAndJoin()
                release.countDown()

                val second = withTimeout(30_000) { previewer.preview(server.url("/slow")) }

                assertEquals("A made-up article", second?.title)
            }
        } finally {
            release.countDown()
        }
    }

    @Test
    fun cancellingEndsAPreviewThatWaitsForASlowPage() {
        val release = CountDownLatch(1)
        val asked = CountDownLatch(1)
        server.answer("/slow", "text/html") {
            asked.countDown()
            release.await(20, TimeUnit.SECONDS)
            page(ALL_TAGS).toByteArray()
        }
        try {
            runBlocking(Dispatchers.IO) {
                val preview = async { UnfurlLinkPreviewer().preview(server.url("/slow")) }
                assertTrue(asked.await(10, TimeUnit.SECONDS))
                withTimeout(5_000) { preview.cancelAndJoin() }
            }
            assertEquals(listOf("/slow"), server.requests)
        } finally {
            release.countDown()
        }
    }

    // A page whose text arrives slowly, after its headers

    /** Only the test moves this clock, so a time limit passes when the test says so. */
    private val clock = TestCoroutineScheduler()

    private fun <T> onClock(work: suspend () -> T): Deferred<T> =
        CoroutineScope(UnconfinedTestDispatcher(clock)).async { work() }

    private fun <T> Deferred<T>.result(): T = runBlocking {
        withTimeout(TimeUnit.SECONDS.toMillis(STUCK)) { await() }
    }

    private fun Deferred<*>.cancelled() = runBlocking {
        withTimeout(TimeUnit.SECONDS.toMillis(STUCK)) { cancelAndJoin() }
    }

    private fun details(watched: WatchedClient) =
        PageDetails(FakeRepository(), UnfurlLinkPreviewer(PageUnfurler(watched.client)))

    @Test
    fun theTimeLimitEndsTheDownloadOfAPageThatNeverEnds() {
        val page = server.drips("/endless")
        val watched = WatchedClient()
        val details = details(watched)

        // Too late is no answer: the next one asks again.
        repeat(2) {
            val preview = onClock { details.of(server.url("/endless")) }
            watched.awaitReaderInTheText()
            clock.advanceTimeBy(PREVIEW_TIMEOUT_MS)
            assertFalse("it ended before the limit", preview.isCompleted)
            clock.runCurrent()

            assertNull(preview.result())
            page.awaitHungUp()
        }
        assertEquals(listOf("/endless", "/endless"), server.requests)
    }

    @Test
    fun aCancelEndsTheDownloadInTheMiddleOfAPage() {
        val page = server.drips("/endless")
        val watched = WatchedClient()

        val preview = onClock { PageUnfurler(watched.client).unfurl(server.url("/endless")) }
        watched.awaitReaderInTheText()
        preview.cancelled()

        page.awaitHungUp()
        assertEquals(listOf("/endless"), server.requests)
    }

    @Test
    fun aCancelEndsAPageThatStopsInTheMiddle() {
        val page = server.drips("/stuck", stops = true)
        val watched = WatchedClient()

        val preview = onClock { PageUnfurler(watched.client).unfurl(server.url("/stuck")) }
        // It has all that was sent, and waits for the next byte.
        watched.awaitReaderInTheText()
        preview.cancelled()

        page.goOn.countDown()
        page.awaitHungUp()
    }

    @Test
    fun aCancelOrTheTimeLimitJustAsTheAnswerArrivesEndsTheDownloadToo() {
        for (byLimit in listOf(true, false)) {
            val page = server.drips("/arrives-$byLimit")
            val watched = WatchedClient()
            val steps = StepByStep()
            val previewer = UnfurlLinkPreviewer(PageUnfurler(watched.client, steps))
            val details = PageDetails(FakeRepository(), previewer)

            val preview = onClock { details.of(server.url("/arrives-$byLimit")) }
            // It asks for the page.
            steps.next().run()
            // The answer is there, and the fetch has not gone on with it yet.
            val takesTheAnswer = steps.next()
            if (byLimit) {
                clock.advanceTimeBy(PREVIEW_TIMEOUT_MS)
                clock.runCurrent()
            } else {
                preview.cancel()
            }
            takesTheAnswer.run()
            while (!preview.isCompleted) steps.next().run()

            page.awaitHungUp()
            assertTrue("nobody closed the answer", watched.closed.await(STUCK, TimeUnit.SECONDS))
        }
    }

    @Test
    fun aSlowPageThatEndsInTimeGivesItsDetailsAndIsAskedForOnce() {
        val slow = server.drips("/slow", stops = true, ends = true)
        val watched = WatchedClient()
        val details = details(watched)

        val first = onClock { details.of(server.url("/slow")) }
        watched.awaitReaderInTheText()
        clock.advanceTimeBy(PREVIEW_TIMEOUT_MS - 1)
        clock.runCurrent()
        slow.goOn.countDown()

        repeat(2) { time ->
            val asked = if (time == 0) first else onClock { details.of(server.url("/slow")) }
            val page = asked.result()
            assertEquals("A made-up article", page?.title)
            assertEquals("article", page?.mediaType)
        }
        assertEquals(listOf("/slow"), server.requests)
    }

    @Test
    fun noLinkGetsToTheLogWhenAPageGivesNoPreview() {
        server.answer("/private.pdf", "application/pdf") { "%PDF".toByteArray() }
        server.breakOff("/private-broken")
        server.redirect("/private-round", "/private-round")
        server.drips("/private-endless")
        val badPicture = """<meta property="og:image" content="http://">"""
        server.html("/private-page", page(head = badPicture))
        val printed = ByteArrayOutputStream()
        val (out, err) = System.out to System.err
        val print = PrintStream(printed, true)
        System.setOut(print)
        System.setErr(print)
        try {
            val watched = WatchedClient()
            val details = details(watched)
            for (path in listOf(".pdf", "-broken", "-round")) {
                assertNull(path, onClock { details.of(server.url("/private$path")) }.result())
            }
            val tooLate = onClock { details.of(server.url("/private-endless")) }
            watched.awaitReaderInTheText()
            clock.advanceTimeBy(PREVIEW_TIMEOUT_MS)
            clock.runCurrent()
            assertNull(tooLate.result())
            onClock { details.of(server.url("/private-page")) }.result()

            val watchedToo = WatchedClient()
            val link = server.url("/private-endless")
            val cancelled = onClock { PageUnfurler(watchedToo.client).unfurl(link) }
            watchedToo.awaitReaderInTheText()
            cancelled.cancelled()
            // Nothing listens there.
            assertNull(onClock { details.of("http://127.0.0.1:1/private") }.result())
        } finally {
            System.setOut(out)
            System.setErr(err)
        }

        val logged = ShadowLog.getLogs().map { "${it.msg} ${it.throwable}" } + printed.toString()
        for (text in listOf("private", "127.0.0.1", "Failed to")) {
            logged.forEach { assertFalse(it, text in it) }
        }
    }
}

/** Seconds after which a test that waits for what never comes ends and fails. No check is about it. */
private const val STUCK = 60L

/** Runs its work only when the test does, piece by piece, so that something can come in between. */
private class StepByStep : CoroutineDispatcher() {
    private val waiting = LinkedBlockingQueue<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        waiting += block
    }

    /** The next piece of work, once there is one. */
    fun next(): Runnable =
        checkNotNull(waiting.poll(STUCK, TimeUnit.SECONDS)) { "no more work came" }
}

/** The client of the library, and what it does with a page that [PageServer.drips]. */
private class WatchedClient {
    /** Opens when an answer was read to its end or closed, so that its connection is free. */
    val closed = CountDownLatch(1)

    val client: OkHttpClient = Unfurler.defaultOkHttpClient().newBuilder()
        .eventListener(object : EventListener() {
            override fun connectionReleased(call: Call, connection: Connection) = closed.countDown()
        })
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            val body = response.body!!
            val source = Watched(body.source()).buffer()
            response.newBuilder()
                .body(source.asResponseBody(body.contentType(), body.contentLength())).build()
        }
        .build()

    private val inTheText = Semaphore(0)

    /** Waits until the reader of a page has got its first [PARTS] parts and asks for more. */
    fun awaitReaderInTheText() =
        assertTrue("nobody reads the text", inTheText.tryAcquire(STUCK, TimeUnit.SECONDS))

    private inner class Watched(source: Source) : ForwardingSource(source) {
        private var got = 0L
        private var told = false

        override fun read(sink: Buffer, byteCount: Long): Long {
            if (!told && got >= DRIPS_HEAD.length + PARTS) {
                told = true
                inTheText.release()
            }
            return super.read(sink, byteCount).also { if (it > 0) got += it }
        }
    }
}

/** The parts of a page that a test waits for, so that its reader is in the middle of it. */
private const val PARTS = 10

private const val ALL_TAGS = """
<title>The title of the tab</title>
<meta property="og:title" content="A made-up article">
<meta property="og:description" content="What it says">
<meta property="og:image" content="/picture.jpg">
<meta property="og:site_name" content="Made-up News">
<meta property="og:type" content="article">
<link rel="apple-touch-icon" sizes="60x60" href="/icon-60.png">
<link rel="apple-touch-icon" sizes="180x180" href="/icon-180.png">
"""

/** What a page that [PageServer.drips] sends before its parts. */
private const val DRIPS_HEAD = "<!doctype html><html><head>$ALL_TAGS</head><body>"

private fun page(head: String, padding: Int = 0) =
    "<!doctype html><html><head>$head</head><body>${"x".repeat(padding)}</body></html>"

/** What a page does with a request for its first part. */
private enum class Ranges {
    /** Sends the whole page, whatever was asked. */
    IGNORED,

    /** Sends the part when the request for it is valid, else the whole page. */
    HONOURED,

    /** As [HONOURED], but answers a request that is not valid with 416 and no page. */
    STRICT
}

/** A web server on this computer with made-up pages. It counts what it was asked and what it sent. */
private class PageServer : AutoCloseable {
    val requests = CopyOnWriteArrayList<String>()
    val bytesSent get() = sent.sum()

    /** The ports that requests came from: one for each connection. */
    val clientPorts = CopyOnWriteArraySet<Int>()

    private val sent = CopyOnWriteArrayList<Long>()
    private val threads: ExecutorService = Executors.newCachedThreadPool()
    private val http = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0).apply {
        executor = threads
        start()
    }

    fun url(path: String) = "http://127.0.0.1:${http.address.port}$path"

    fun html(
        path: String,
        page: String,
        ranges: Ranges = Ranges.IGNORED,
        charset: Charset = Charsets.UTF_8
    ) = answer(path, "text/html", ranges) { page.toByteArray(charset) }

    fun answer(
        path: String,
        type: String,
        ranges: Ranges = Ranges.IGNORED,
        body: () -> ByteArray
    ) = on(path) { exchange ->
        val whole = body()
        val asked = exchange.requestHeaders.getFirst("Range")
        val last = asked?.let { Regex("bytes=0-(\\d+)").matchEntire(it) }?.groupValues?.get(1)?.toLong()
        exchange.responseHeaders.add("Content-Type", type)
        when {
            ranges == Ranges.IGNORED || (last == null && ranges == Ranges.HONOURED) ->
                exchange.send(200, whole)

            last == null -> exchange.send(416, ByteArray(0))
            else -> exchange.send(206, whole.copyOf(minOf(last + 1, whole.size.toLong()).toInt()))
        }
    }

    fun redirect(path: String, target: String) = on(path) { exchange ->
        exchange.responseHeaders.add("Location", target)
        exchange.send(302, ByteArray(0))
    }

    /**
     * What a page that [drips] does: [goOn] lets one that stopped send again, and [awaitHungUp] waits
     * until a reader of it is gone.
     */
    class Drip {
        val goOn = CountDownLatch(1)
        val hungUp = Semaphore(0)

        fun awaitHungUp() =
            assertTrue("the download went on", hungUp.tryAcquire(STUCK, TimeUnit.SECONDS))
    }

    /**
     * Sends the headers and the head of a page at once, then a byte at a time, for as long as somebody
     * reads it and the server runs. One that [stops] waits for [Drip.goOn] after [PARTS] parts, and
     * when it [ends] too, that is its end.
     */
    fun drips(path: String, stops: Boolean = false, ends: Boolean = false): Drip {
        val drip = Drip()
        on(path) { exchange ->
            exchange.responseHeaders.add("Content-Type", "text/html")
            exchange.sendResponseHeaders(200, 0)
            try {
                val body = exchange.responseBody
                body.write(DRIPS_HEAD.toByteArray())
                var part = 0
                while (true) {
                    if (part++ == PARTS && stops) {
                        drip.goOn.await()
                        if (ends) break
                    }
                    body.write('x'.code)
                    body.flush()
                    Thread.sleep(10)
                }
                body.close()
            } catch (expected: IOException) {
                drip.hungUp.release()
            } finally {
                exchange.close()
            }
        }
        return drip
    }

    /** Closes the connection without an answer. */
    fun breakOff(path: String) = on(path) { it.close() }

    private fun on(path: String, handle: (HttpExchange) -> Unit) {
        http.createContext(path) { exchange ->
            requests += exchange.requestURI.path
            clientPorts += exchange.remoteAddress.port
            handle(exchange)
        }
    }

    private fun HttpExchange.send(status: Int, body: ByteArray) {
        sent += body.size.toLong()
        sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) responseBody.use { it.write(body) }
        close()
    }

    override fun close() {
        http.stop(0)
        threads.shutdownNow()
    }
}

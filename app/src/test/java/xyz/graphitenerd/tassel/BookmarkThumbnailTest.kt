package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ColorImage
import coil3.ImageLoader
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.size.Size
import coil3.test.FakeImageLoaderEngine
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.ui.BookmarkThumbnail

/** Bookmark images are requested at the size they are drawn, not at a fixed size. */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class BookmarkThumbnailTest {

    @get:Rule
    val compose = createComposeRule()

    private val requested = ConcurrentHashMap<String, Size>()

    private val imageLoader = ImageLoader.Builder(
        ApplicationProvider.getApplicationContext<Context>()
    )
        .coroutineContext(Dispatchers.Unconfined)
        .components {
            add(
                object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                        requested[chain.request.data.toString()] = chain.size
                        return chain.proceed()
                    }
                }
            )
            add(FakeImageLoaderEngine.Builder().default(ColorImage()).build())
        }
        .build()

    @Test
    fun thumbnail_and_favicon_are_requested_at_their_drawn_pixel_size() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f)) {
                Column {
                    // The row draws the thumbnail in a 72 dp box with 4 dp padding: 64 dp of image.
                    BookmarkThumbnail(
                        url = THUMBNAIL,
                        contentDescription = "thumbnail",
                        modifier = Modifier.size(72.dp).padding(4.dp),
                        imageLoader = imageLoader
                    )
                    BookmarkThumbnail(
                        url = FAVICON,
                        contentDescription = "favicon",
                        modifier = Modifier.size(24.dp),
                        imageLoader = imageLoader
                    )
                }
            }
        }

        compose.waitUntil(timeoutMillis = 5_000) { requested.size == 2 }

        assertEquals(Size(128, 128), requested[THUMBNAIL])
        assertEquals(Size(48, 48), requested[FAVICON])
    }

    private companion object {
        const val THUMBNAIL = "https://example.com/thumbnail.png"
        const val FAVICON = "https://example.com/favicon.png"
    }
}

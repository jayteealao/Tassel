package xyz.graphitenerd.tassel

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.PhoneContent
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.SignOutUiState.Done
import xyz.graphitenerd.tassel.screens.login.LoginPhase

/** The pictures of the bookmarks go from the phone with them, and only then. */
@OptIn(DelicateCoilApi::class)
@RunWith(AndroidJUnit4::class)
class PicturesAfterSignOutTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule
    val folder = TemporaryFolder()
    private val cloud = FakeCloud()
    private val phone = Phone(cloud, signedIn = true)
    private lateinit var images: ImageLoader

    @Before
    fun fill() {
        images = ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizeBytes(1_000_000).build() }
            .diskCache {
                DiskCache.Builder().directory(folder.newFolder().toOkioPath())
                    .maxSizeBytes(1_000_000).build()
            }
            .build()
        SingletonImageLoader.setUnsafe(images)
        putPicture()
        phone.save(Bookmark(id = 1, rawUrl = "https://site.example/1", folderId = 1))
        phone.settle()
        assertPicture(kept = true)
    }

    private fun putPicture() {
        val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        images.memoryCache!![MemoryCache.Key(PICTURE)] = MemoryCache.Value(bitmap.asImage())
        val disk = images.diskCache!!
        val editor = disk.openEditor(PICTURE)!!
        disk.fileSystem.write(editor.data) { writeUtf8("pixels") }
        disk.fileSystem.write(editor.metadata) { writeUtf8("") }
        editor.commit()
    }

    @After
    fun close() {
        phone.close()
        context.deleteDatabase(FILE)
        images.diskCache!!.shutdown()
        SingletonImageLoader.reset()
    }

    private fun assertPicture(kept: Boolean) {
        val inMemory = images.memoryCache!![MemoryCache.Key(PICTURE)]
        val onDisk = images.diskCache!!.openSnapshot(PICTURE).also { it?.close() }
        for (found in listOf(inMemory, onDisk)) if (kept) assertNotNull(found) else assertNull(found)
    }

    @Test
    fun a_sign_out_removes_them() {
        assertEquals(Done, phone.signOut())
        assertPicture(kept = false)
    }

    @Test
    fun a_sign_out_that_was_cancelled_keeps_them() {
        cloud.offline = true
        phone.save(Bookmark(id = 2, rawUrl = "https://site.example/2", folderId = 1))
        phone.signOut()
        phone.answer(lose = false)
        assertPicture(kept = true)
    }

    @Test
    fun another_account_does_not_find_them() {
        phone.accounts.signOut()
        phone.accounts.uid = FakeCloud.OTHER_ACCOUNT
        assertEquals(LoginPhase.Done, phone.signIn())
        assertPicture(kept = false)
    }

    @Test
    fun the_same_account_keeps_them() {
        phone.accounts.signOut()
        assertEquals(LoginPhase.Done, phone.signIn())
        assertPicture(kept = true)
    }

    // What a start does on a phone that holds nobody's bookmarks

    private fun startAgain(phone: Phone): Phone {
        phone.close()
        return Phone(cloud, file = FILE).also { it.started() }
    }

    @Test
    fun a_phone_that_stays_signed_out_keeps_the_pictures_from_start_to_start() {
        var other = Phone(cloud, signedIn = true, file = FILE)
        assertEquals(Done, other.signOut())
        putPicture()

        repeat(2) { other = startAgain(other) }

        assertPicture(kept = true)
        other.close()
    }

    @Test
    fun a_failed_sign_in_does_not_cost_the_pictures_at_the_next_start() {
        val failures = listOf<(Phone) -> Unit>(
            { it.accounts.failWith = IllegalStateException("no") },
            { cloud.offline = true }
        )
        for (fail in failures) {
            var other = Phone(cloud, file = FILE)
            fail(other)
            assertEquals(LoginPhase.Failed, other.signIn())

            other = startAgain(other)

            assertPicture(kept = true)
            other.close()
            context.deleteDatabase(FILE)
        }
    }

    @Test
    fun a_start_removes_them_once_when_the_app_was_closed_right_after_the_phone_was_emptied() {
        var other = Phone(cloud, file = FILE)
        runBlocking {
            other.db.phoneContentDao().put(PhoneContent(account = null, sessionUnfinished = true))
        }

        other = startAgain(other)
        assertPicture(kept = false)
        putPicture()
        other = startAgain(other)

        assertPicture(kept = true)
        other.close()
    }

    private companion object {
        const val FILE = "pictures-test.db"
        const val PICTURE = "https://site.example/preview.png"
    }
}

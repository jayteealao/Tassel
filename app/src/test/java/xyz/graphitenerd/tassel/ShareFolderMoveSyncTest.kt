package xyz.graphitenerd.tassel

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange

/**
 * A folder change on the share card stays on this phone: the card sends the final bookmark when it
 * closes, and not at all when the save is undone, so the move itself must send nothing.
 */
@RunWith(AndroidJUnit4::class)
class ShareFolderMoveSyncTest {
    private val cloud = FakeCloud()
    private val phone = Phone(cloud, signedIn = true)
    private val stored =
        Bookmark(id = 7, rawUrl = "https://example.com/a", title = "A", folderId = 1)

    @After
    fun close() = phone.close()

    @Test
    fun a_folder_change_moves_the_bookmark_and_sends_nothing_to_the_cloud() {
        val work = phone.folder("Work")
        phone.settle()
        runBlocking {
            phone.bookmarks.addBookmark(stored.copy(synced = true))
            phone.bookmarks.updateBookmarkFolder(7, stored.rawUrl, work)
        }
        phone.settle()

        assertEquals(work, phone.bookmark(7).folderId)
        assertFalse("the moved bookmark waits for the card to close", phone.bookmark(7).synced)
        assertTrue(cloud.bookmarks.isEmpty())
    }

    /** Undo on the card, after its change of the folder. */
    private fun takeBack(before: Bookmark) = runBlocking {
        phone.bookmarks.undoChanges(listOf(BookmarkChange(before, phone.bookmark(7))))
    }

    @Test
    fun an_undo_takes_a_change_back_that_got_to_the_cloud_meanwhile() {
        val work = phone.folder("Work")
        phone.save(stored)
        phone.settle()
        val before = phone.bookmark(7)
        runBlocking { phone.bookmarks.updateBookmarkFolder(7, stored.rawUrl, work) }

        // Nothing was sent: the bookmark is as it was.
        takeBack(before)
        assertEquals(before, phone.bookmark(7))

        // The connection came back while the card was open, so the move was sent.
        runBlocking { phone.bookmarks.updateBookmarkFolder(7, stored.rawUrl, work) }
        phone.connect()
        assertEquals(work, cloud.bookmarks.getValue("7")["folderId"])
        takeBack(before)
        phone.connect()

        assertEquals(1L, phone.bookmark(7).folderId)
        assertEquals(1L, cloud.bookmarks.getValue("7")["folderId"])
    }
}

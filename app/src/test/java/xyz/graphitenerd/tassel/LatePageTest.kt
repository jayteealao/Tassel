package xyz.graphitenerd.tassel

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.SignOutUiState
import xyz.graphitenerd.tassel.screens.share.LinkPreview

/**
 * What a page says arrives after its bookmark was saved in the form of Add. Until then a person, a
 * sync or another phone can have done anything with that bookmark.
 */
@RunWith(AndroidJUnit4::class)
class LatePageTest {
    private val cloud = FakeCloud()
    private val phones = mutableListOf<Phone>()

    /** Completed when the page of [LINK] answers. */
    private var page = CompletableDeferred<LinkPreview?>()

    /** The fills that have run to their end, with what each one did. */
    private val fills = CopyOnWriteArrayList<BookmarkChange?>()

    @After
    fun close() = phones.forEach { it.close() }

    private fun phone(signedIn: Boolean = true) = Phone(cloud, signedIn).also { phones += it }

    /** Saves [LINK] in the form of Add, whose page has not answered, and returns the stored row. */
    private fun Phone.saveInForm(title: String = "", sent: Boolean = false): Bookmark {
        val noted = object : IBookmarkRepository by bookmarks {
            override suspend fun fillIn(id: Long, fill: (Bookmark) -> Bookmark): BookmarkChange? =
                bookmarks.fillIn(id, fill).also { fills += it }
        }
        val form = bookmarkForm(
            noted,
            folders,
            Dispatchers.IO,
            route = TasselRoute.AddBookmark(1),
            previewer = { page.await() }
        )
        form.addressField.setTextAndPlaceCursorAtEnd(LINK)
        form.titleField.setTextAndPlaceCursorAtEnd(title)
        awaitThat { form.form.value.canSave }
        var saved = false
        form.saveBookmarkForm { saved = true }
        awaitThat { saved }
        // Another sending, as after a new connection, can take the bookmark along before its page.
        if (sent) connect()
        return byLink(LINK)
    }

    /** The page answers, and all that follows from that is done. */
    private fun Phone.pageAnswers() {
        val before = fills.size
        page.complete(
            LinkPreview("$LINK/", "From the page", "Page text", null, PICTURE, "Site", null)
        )
        awaitThat { fills.size > before }
        settle()
    }

    /** A cloud document from long ago, without a title. */
    private fun fields(id: Long, link: String): Array<Pair<String, Any?>> =
        arrayOf("id" to id, "rawUrl" to link, "folderId" to 1L, "creationDate" to 1L)

    private fun cloudRow() = cloud.bookmarks.values.single { it["rawUrl"] == LINK }

    @Test
    fun a_title_and_a_folder_that_were_changed_meanwhile_stay() {
        val phone = phone()
        val work = phone.folder("Work")
        val id = phone.saveInForm().id
        phone.edit(id) { it.copy(title = "Mine") }
        runBlocking { phone.bookmarks.moveBookmarks(listOf(id), work) }
        val changedAt = phone.bookmark(id).changedAt

        phone.pageAnswers()

        val row = phone.bookmark(id)
        assertEquals(
            listOf("Mine", work, "Page text", PICTURE),
            listOf(row.title, row.folderId, row.desc, row.imageUrl)
        )
        assertEquals("no edit", changedAt, row.changedAt)
        assertEquals("Mine" to "Page text", cloudRow().let { it["title"] to it["desc"] })
    }

    @Test
    fun a_title_that_was_taken_away_and_a_link_that_was_changed_stay() {
        val phone = phone()
        val id = phone.saveInForm("Typed").id
        phone.edit(id) { it.copy(title = null) }
        phone.pageAnswers()
        assertEquals(null to "Page text", phone.bookmark(id).let { it.title to it.desc })
        phone.deleteForGood(id)
        phone.settle()

        page = CompletableDeferred()
        val other = phone.saveInForm().id
        phone.edit(other) { it.copy(rawUrl = "https://new.example/", url = "https://new.example/") }
        phone.pageAnswers()
        val row = phone.bookmark(other)
        assertEquals(
            listOf("https://new.example/", null, null),
            listOf(row.url, row.title, row.desc)
        )
    }

    @Test
    fun a_deleted_bookmark_does_not_come_back_and_its_undo_brings_back_what_was_there() {
        val phone = phone()
        val saved = phone.saveInForm(sent = true)
        phone.delete(saved.id)

        phone.pageAnswers()

        assertTrue(phone.all().isEmpty())
        phone.undo()
        assertEquals(saved.id, phone.byLink(LINK).id)
        assertNull(phone.byLink(LINK).title)

        phone.delete(saved.id)
        phone.messageCloses()
        phone.settle()
        assertTrue(phone.all().isEmpty() && cloud.bookmarks.isEmpty())
    }

    @Test
    fun a_page_that_answers_after_the_undo_fills_in() {
        val phone = phone()
        val saved = phone.saveInForm()
        phone.delete(saved.id)
        phone.undo()

        phone.pageAnswers()

        assertEquals("From the page", phone.bookmark(saved.id).title)
        assertEquals("From the page", cloudRow()["title"])
    }

    @Test
    fun an_emptied_phone_and_another_account_with_the_link_are_left_alone() {
        val phone = phone()
        phone.saveInForm(sent = true)
        assertEquals(SignOutUiState.Done, phone.signOut())
        cloud.putOtherBookmark(5, *fields(5, LINK))
        phone.accounts.uid = FakeCloud.OTHER_ACCOUNT
        phone.signIn()
        val theirs = phone.all()
        assertEquals(listOf(5L), theirs.map { it.id })
        val cloudBefore = cloud.bookmarks to cloud.otherBookmarks

        phone.pageAnswers()

        assertEquals(theirs, phone.all())
        assertEquals(cloudBefore, cloud.bookmarks to cloud.otherBookmarks)

        phone.signOut()
        page = CompletableDeferred()
        phone.saveInForm()
        phone.deleteForGood(phone.byLink(LINK).id)
        phone.pageAnswers()
        assertTrue(phone.all().isEmpty())
    }

    @Test
    fun the_first_bookmark_that_a_sign_in_put_in_its_place_is_left_alone() {
        cloud.putBookmark(7, *fields(7, LINK))
        val phone = phone(signedIn = false)
        phone.saveInForm()
        phone.signIn()
        val first = phone.all().single()
        assertEquals(7L, first.id)

        phone.pageAnswers()

        assertEquals(first, phone.all().single())
    }

    @Test
    fun the_details_follow_a_bookmark_that_was_sent_already_and_beat_no_change() {
        val phone = phone()
        val saved = phone.saveInForm(sent = true)
        assertNull(cloudRow()["title"])

        phone.pageAnswers()

        val row = phone.bookmark(saved.id)
        assertEquals("From the page" to null, cloudRow()["title"] to cloudRow()["changedAt"])
        assertEquals(
            listOf(null, saved.creationDate, true, true),
            listOf(row.changedAt, row.lastChange(), row.asSaved, row.synced)
        )
    }

    @Test
    fun an_edit_on_another_phone_wins_over_details_that_come_later() {
        val phone = phone()
        val id = phone.saveInForm(sent = true).id
        val other = phone(signedIn = false)
        other.signIn()
        other.edit(id) { it.copy(title = "Edited there") }
        other.settle()

        phone.pageAnswers()

        assertEquals("Edited there", cloudRow()["title"])
        assertEquals("Edited there", phone.bookmark(id).title)
    }

    @Test
    fun a_bookmark_that_another_phone_deleted_does_not_come_back_with_its_details() {
        for (signsIn in listOf(false, true)) {
            page = CompletableDeferred()
            // A phone removes nothing when it finds the cloud empty.
            cloud.putBookmark(9, *fields(9, "https://stays.example/"))
            val phone = phone()
            val id = phone.saveInForm(sent = true).id
            val other = phone(signedIn = false)
            other.signIn()
            other.deleteForGood(id)
            other.settle()
            assertEquals(setOf("9"), cloud.bookmarks.keys)
            if (signsIn) {
                // The details wait for a connection, and the download comes first.
                cloud.offline = true
                phone.pageAnswers()
                cloud.offline = false
            } else {
                phone.pageAnswers()
            }

            assertEquals("signs in $signsIn", setOf("9"), cloud.bookmarks.keys)
            phone.accounts.signOut()
            phone.signIn()

            assertEquals("signs in $signsIn", listOf(9L), phone.all().map { it.id })
            assertEquals(setOf("9"), cloud.bookmarks.keys)
        }
    }

    private companion object {
        const val LINK = "https://late.example/page"
        const val PICTURE = "https://late.example/p.png"
    }
}

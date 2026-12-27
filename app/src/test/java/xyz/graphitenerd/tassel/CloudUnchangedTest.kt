package xyz.graphitenerd.tassel

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.repository.FolderMoves
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.screens.share.PageDetails
import xyz.graphitenerd.tassel.screens.share.SharePhase
import xyz.graphitenerd.tassel.screens.share.ShareViewModel

/**
 * Only a real change of a bookmark makes it the newest. The other phone edits bookmark 1, and this
 * one, which has not heard of that, does something that changes nothing or takes a change back: the
 * edit stays.
 */
@RunWith(AndroidJUnit4::class)
class CloudUnchangedTest {
    private val cloud = FakeCloud()
    private val phone = Phone(cloud)
    private val other = Phone(cloud)
    private var work = 0L
    private var inner = 0L

    /** Bookmark 1 is in Work, and Inner is a folder in Work; both phones know them. */
    @Before
    fun fill() {
        phone.signIn()
        work = phone.folder("Work")
        inner = phone.folder("Inner", work)
        phone.save(
            Bookmark(
                id = 1,
                rawUrl = LINK,
                url = LINK,
                title = "Title",
                folderId = work,
                creationDate = 1_000
            )
        )
        phone.settle()
        other.signIn()
    }

    @After
    fun close() {
        phone.close()
        other.close()
    }

    private fun Phone.deleteWork(): Deletion = runBlocking {
        bookmarks.delete(emptyList(), listOf(work))
    }

    private fun Phone.undo(deletion: Deletion) {
        bookmarks.undoDelete(deletion) { error("the Undo failed") }
        settle()
    }

    private fun otherEdits() {
        other.edit(1) { it.copy(title = "Theirs") }
        other.settle()
        assertEquals("Theirs", cloud.bookmarks.getValue("1")["title"])
    }

    /** The edit of the other phone is in the cloud, in [folder], and gets to this phone. */
    private fun assertTheirsStays(folder: Long = work) {
        phone.connect()
        assertEquals("Theirs", cloud.bookmarks.getValue("1")["title"])
        assertEquals(folder, cloud.bookmarks.getValue("1")["folderId"])
        phone.accounts.signOut()
        phone.signIn()
        assertEquals("Theirs", phone.bookmark(1).title)
        assertEquals(folder, phone.bookmark(1).folderId)
        assertEquals("Theirs", cloud.bookmarks.getValue("1")["title"])
    }

    // The delete of a folder, and its Undo

    @Test
    fun the_undo_of_a_folder_delete_puts_everything_back_as_it_was() {
        val before = phone.all() to phone.allFolders().toSet()
        otherEdits()
        val deletion = phone.deleteWork()
        phone.connect()

        phone.undo(deletion)

        assertEquals(before, phone.all() to phone.allFolders().toSet())
        assertEquals(setOf("$work", "$inner"), cloud.folders.keys)
        assertTheirsStays()
    }

    @Test
    fun the_undo_of_two_nested_folders_puts_everything_back_as_it_was() {
        phone.save(Bookmark(id = 2, rawUrl = "$LINK/2", folderId = inner))
        phone.settle()
        val before = phone.all().toSet() to phone.allFolders().toSet()
        otherEdits()
        val deletion = runBlocking { phone.bookmarks.delete(emptyList(), listOf(inner, work)) }
        phone.connect()

        phone.undo(deletion)

        assertEquals(before, phone.all().toSet() to phone.allFolders().toSet())
        assertTheirsStays()
    }

    @Test
    fun a_sign_in_before_the_undo_of_a_folder_delete_does_not_make_it_newer() {
        otherEdits()
        val deletion = phone.deleteWork()
        phone.accounts.signOut()
        phone.signIn()

        phone.undo(deletion)

        assertEquals("Theirs", phone.bookmark(1).title)
        assertTheirsStays()
    }

    @Test
    fun an_edit_made_while_the_undo_is_open_stays_and_goes_back_with_the_folder() {
        val deletion = phone.deleteWork()
        phone.edit(1) { it.copy(title = "Mine") }
        phone.open(phone.bookmark(1))
        phone.settle()

        phone.undo(deletion)
        phone.connect()

        assertEquals("Mine", phone.bookmark(1).title)
        assertEquals(1, phone.bookmark(1).openCount)
        assertEquals(work, phone.bookmark(1).folderId)
        assertEquals("Mine", cloud.bookmarks.getValue("1")["title"])
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
    }

    @Test
    fun a_folder_delete_that_stands_moves_the_content_in_the_cloud() {
        val deletion = phone.deleteWork()
        phone.connect()
        assertEquals("the Undo is open", work, cloud.bookmarks.getValue("1")["folderId"])

        phone.bookmarks.deleteStands(deletion)
        phone.settle()

        assertEquals(1L, cloud.bookmarks.getValue("1")["folderId"])
        assertEquals(1L, cloud.folders.getValue("$inner")["parentId"])
        assertEquals(setOf("$inner"), cloud.folders.keys)
    }

    // The edit form

    private fun form(change: (NewBookmarkViewModel) -> Unit = {}, meanwhile: () -> Unit = {}) {
        val form = bookmarkForm(
            phone.bookmarks,
            phone.folders,
            Dispatchers.IO,
            SavedStateHandle(),
            TasselRoute.EditBookmark(1)
        )
        phone.awaitThat { form.form.value.isEdit && !form.form.value.loading }
        meanwhile()
        change(form)
        var saved = false
        form.saveBookmarkForm { saved = true }
        phone.awaitThat { saved }
        form.viewModelScope.cancel()
        phone.settle()
    }

    @Test
    fun saving_the_form_without_a_change_changes_nothing() {
        val before = phone.bookmark(1)
        otherEdits()

        form()

        assertEquals(before, phone.bookmark(1))
        assertTheirsStays()
    }

    @Test
    fun a_form_opened_before_a_newer_version_came_saves_only_what_was_changed_in_it() {
        val newer = {
            otherEdits()
            phone.accounts.signOut()
            phone.signIn()
            Unit
        }
        form(meanwhile = newer)
        assertEquals("Theirs", phone.bookmark(1).title)

        val link = "https://changed.example/"
        form({ it.addressField.setTextAndPlaceCursorAtEnd(link) }) {
            other.edit(1) { it.copy(title = "Theirs", isFavorite = true) }
            other.settle()
            phone.accounts.signOut()
            phone.signIn()
        }

        assertEquals(link, phone.bookmark(1).rawUrl)
        assertEquals(true, phone.bookmark(1).isFavorite)
        assertTheirsStays()
    }

    // Moves, marks and the share card

    @Test
    fun a_move_to_the_same_folder_and_a_mark_that_is_set_already_change_nothing() {
        val before = phone.all() to phone.allFolders()
        otherEdits()

        runBlocking {
            phone.bookmarks.moveBookmarks(listOf(1), work)
            phone.bookmarks.updateBookmarkFolder(1, LINK, work)
            phone.folders.moveFolders(listOf(inner), work)
        }
        phone.bookmarks.updateFavoriteStatus(LINK, false)
        phone.settle()

        assertEquals(before, phone.all() to phone.allFolders())
        assertTheirsStays()
    }

    @Test
    fun the_undo_of_a_move_that_was_not_sent_puts_the_bookmark_back_as_it_was() {
        val before = phone.bookmark(1)
        otherEdits()
        cloud.offline = true
        val moves = FolderMoves(phone.bookmarks, phone.folders)
        val moved = runBlocking { moves.move(listOf(1), emptyList(), 1) }!!
        assertFalse(phone.bookmark(1).synced)
        runBlocking { moves.undo(moved) }
        phone.settle()

        assertEquals(before, phone.bookmark(1))
        assertTheirsStays()
    }

    @Test
    fun the_undo_of_a_move_that_was_sent_wins_over_the_move_and_not_over_a_later_edit() {
        val moves = FolderMoves(phone.bookmarks, phone.folders)
        val moved = runBlocking { moves.move(listOf(1), emptyList(), inner) }!!
        phone.settle()
        runBlocking { moves.undo(moved) }
        phone.settle()
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])

        val again = runBlocking { moves.move(listOf(1), emptyList(), inner) }!!
        phone.settle()
        otherEdits()
        runBlocking { moves.undo(again) }
        phone.settle()

        assertTheirsStays()
    }

    @Test
    fun the_undo_of_a_move_whose_upload_is_on_its_way_wins_over_the_move() {
        val moves = FolderMoves(phone.bookmarks, phone.folders)
        val slow = CountDownLatch(1).also { cloud.slow = it }
        cloud.begun.clear()
        val moved = runBlocking { moves.move(listOf(1), emptyList(), inner) }!!
        phone.awaitThat { "1" in cloud.begun }
        runBlocking { moves.undo(moved) }

        slow.countDown()
        phone.settle()

        assertEquals(work, phone.bookmark(1).folderId)
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
        assertTrue(phone.bookmark(1).synced)
    }

    // The preview of the page, which can fill in between a move and its Undo

    private fun Phone.fillIn() = runBlocking {
        bookmarks.fillIn(1) { it.copy(desc = "Page text", imageUrl = "https://site.example/p.png") }
        bookmarks.sendToCloud()
    }

    private fun assertFilledIn(title: String?) {
        phone.connect()
        val row = phone.bookmark(1)
        assertEquals(listOf(work, title, "Page text"), listOf(row.folderId, row.title, row.desc))
        val sent = cloud.bookmarks.getValue("1")
        assertEquals(
            listOf(work, title, "Page text"),
            listOf(sent["folderId"], sent["title"], sent["desc"])
        )
    }

    @Test
    fun the_undo_of_a_move_keeps_the_preview_that_came_since() {
        val moves = FolderMoves(phone.bookmarks, phone.folders)
        for (sent in listOf(true, false)) {
            cloud.offline = !sent
            val moved = runBlocking { moves.move(listOf(1), emptyList(), inner) }!!
            phone.settle()
            phone.fillIn()
            phone.settle()

            runBlocking { moves.undo(moved) }
            phone.settle()

            assertFilledIn("Title")
        }
    }

    @Test
    fun the_undo_of_a_folder_delete_keeps_the_preview_and_is_no_newer() {
        val changedAt = phone.bookmark(1).changedAt
        val deletion = phone.deleteWork()
        phone.fillIn()
        phone.settle()

        phone.undo(deletion)

        assertFilledIn("Title")
        assertEquals(changedAt, phone.bookmark(1).changedAt)
    }

    @Test
    fun the_undo_of_a_move_that_was_sent_wins_over_the_move_when_the_link_was_saved_again_since() {
        val moves = FolderMoves(phone.bookmarks, phone.folders)
        val moved = runBlocking { moves.move(listOf(1), emptyList(), inner) }!!
        phone.settle()
        runBlocking {
            phone.bookmarks.saveIfFree(Bookmark(rawUrl = LINK), isNew = true)
            moves.undo(moved)
        }
        phone.settle()

        assertEquals(work, phone.bookmark(1).folderId)
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
    }

    /** Where the share card does its work, as it goes on when the card is closed. */
    private val cardWork = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun share(): ShareViewModel {
        val card = ShareViewModel(
            phone.bookmarks,
            phone.folders,
            PageDetails(phone.bookmarks) { null },
            Dispatchers.IO,
            cardWork,
            SavedStateHandle()
        )
        card.start(LINK, null)
        phone.awaitThat { card.state.value.phase == SharePhase.Saved }
        return card
    }

    private fun ShareViewModel.moveTo(folder: Long) {
        changeFolder()
        phone.awaitThat { !folderSheet.state.value.loading }
        folderSheet.pick(folder)
        confirmFolder()
        phone.awaitThat { phone.bookmark(1).folderId == folder }
    }

    @Test
    fun the_share_card_of_a_saved_link_puts_it_back_as_it_was() {
        val before = phone.bookmark(1)
        otherEdits()
        cloud.offline = true
        val card = share()
        card.moveTo(inner)

        card.undo()
        phone.awaitThat { phone.bookmark(1).folderId == work }

        assertEquals(before, phone.bookmark(1))
        assertTheirsStays()
    }

    @Test
    fun undo_on_the_share_card_leaves_a_newer_version_that_came_meanwhile() {
        val card = share()
        otherEdits()
        phone.accounts.signOut()
        phone.signIn()

        card.undo()
        phone.awaitThat { cardWork.coroutineContext.job.children.none() }
        phone.settle()

        assertEquals("Theirs", phone.bookmark(1).title)
        assertTheirsStays()
    }

    private companion object {
        const val LINK = "https://site.example/1"
    }
}

package xyz.graphitenerd.tassel

import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.screens.SignOutUiState.Done
import xyz.graphitenerd.tassel.screens.SignOutUiState.Question
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy

/**
 * A sign-out sends what waits, empties the phone and ends the session, and asks before anything is
 * lost. The app's repositories, account and cloud code run; [FakeCloud] stands in for Firestore.
 */
@RunWith(AndroidJUnit4::class)
class CloudSignOutTest {
    private val cloud = FakeCloud()
    private val phones = mutableListOf<Phone>()

    private fun phone(signedIn: Boolean = true, file: String? = null) =
        Phone(cloud, signedIn, file).also { phones += it }

    /** A signed-in phone whose bookmarks [ids] are in the cloud. */
    private fun phoneWith(vararg ids: Long, file: String? = null): Phone {
        val phone = phone(file = file)
        ids.forEach { phone.save(mark(it)) }
        phone.settle()
        assertEquals(names(*ids), cloud.bookmarks.keys)
        return phone
    }

    @After
    fun close() {
        cloud.slow?.countDown()
        phones.forEach { it.close() }
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(FILE)
    }

    private fun mark(id: Long, folderId: Long = 1) = Bookmark(
        id = id,
        rawUrl = "https://site.example/$id",
        title = "$SECRET $id",
        folderId = folderId,
        creationDate = 1_000 + id
    )

    private fun putOther(id: Long) = cloud.putOtherBookmark(
        id,
        "id" to id,
        "rawUrl" to "https://site.example/$id",
        "folderId" to 1L,
        "creationDate" to 1_000 + id
    )

    private fun names(vararg ids: Long) = ids.map { "$it" }.toSet()

    private fun Phone.ids() = all().map { it.id }.toSet()

    private fun Phone.assertSignedOutAndEmpty() {
        assertFalse(accounts.hasUser())
        assertEquals(emptySet<Long>(), ids())
        assertEquals(listOf("home"), allFolders().map { it.name })
    }

    // Everything can be sent

    @Test
    fun a_sign_out_sends_what_waits_empties_the_phone_and_the_account_brings_it_back() {
        val phone = phoneWith(1)
        cloud.offline = true
        val work = phone.folder("Work")
        val rust = phone.folder("Rust", work)
        phone.save(mark(2, folderId = rust))
        phone.settle()
        val before = phone.all().map { it.copy(synced = true, cloudOf = "uid-1") }.toSet()
        cloud.offline = false

        assertEquals(Done, phone.signOut())

        phone.assertSignedOutAndEmpty()
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(names(work, rust), cloud.folders.keys)
        assertEquals(emptyList<Long>(), phone.waitingDeletes())

        assertEquals(LoginPhase.Done, phone.signIn())
        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(before.map { it.folderId }, phone.all().map { it.folderId })
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(names(work, rust), cloud.folders.keys)
    }

    @Test
    fun an_open_undo_counts_as_not_used() {
        val phone = phoneWith(1, 2)
        phone.delete(1)
        val deletion = phone.recents.recentScreenState.value.deleteNotice!!.deletion!!

        assertEquals(Done, phone.signOut())

        assertEquals(names(2), cloud.bookmarks.keys)
        phone.awaitThat { phone.recents.recentScreenState.value.deleteNotice == null }
        phone.run(phone.recents) { phone.recents.undoDelete(deletion) }
        phone.assertSignedOutAndEmpty()
        phone.signIn()
        assertEquals(setOf(2L), phone.ids())
    }

    @Test
    fun a_mark_as_sent_from_an_older_version_proves_nothing() {
        val phone = phoneWith(1)
        phone.put(mark(2).copy(synced = true))
        cloud.offline = true
        assertEquals(Question(Unsent(setOf(2), unprovenBookmarks = setOf(2))), phone.signOut())
        phone.answer(lose = false)
        cloud.offline = false

        assertEquals(Done, phone.signOut())

        assertEquals(names(1, 2), cloud.bookmarks.keys)
        phone.assertSignedOutAndEmpty()
    }

    // A message of the session before names a folder or a bookmark of it

    private fun Phone.lastMove() = recents.recentScreenState.value.lastMove

    @Test
    fun a_cancelled_sign_out_leaves_the_message_of_a_move_and_a_finished_one_takes_it_away() {
        val phone = phoneWith(1)
        val cooking = phone.folder("Cooking")
        phone.settle()
        cloud.offline = true
        val move = phone.moveInRecents(listOf(1), cooking)
        assertEquals("Moved 1 bookmark to Cooking", FolderSheetCopy.moved(move))

        assertTrue(phone.signOut() is Question)
        assertNull(phone.answer(lose = false))
        assertEquals(move, phone.lastMove())
        phone.connect()
        assertEquals(Done, phone.signOut())

        phone.awaitThat { phone.lastMove() == null }
        phone.signIn()
        assertNull(phone.lastMove())
        phone.run(phone.recents) { phone.recents.undoMove(move) }
        assertEquals("the move stands", cooking, phone.bookmark(1).folderId)
    }

    @Test
    fun another_account_sees_no_message_of_the_first_and_its_undo_moves_nothing() {
        val phone = phoneWith(1)
        // The numbers that earlier versions gave are the same in every account.
        runBlocking {
            for (id in listOf(3L, 4L)) {
                phone.db.folderDao().insertFolder(BookmarkFolder(id, "Folder $id", parentId = 1))
            }
        }
        cloud.putOtherFolder(4, "Theirs", 1)
        cloud.putOtherFolder(3, "Theirs too", 4)
        val move = phone.moveInFolders(3, target = 4)
        phone.moveInRecents(listOf(1), target = 4)
        phone.settle()
        phone.accounts.signOut()
        assertEquals("the phone still has all of it", move, phone.folderScreen.lastMove.value)
        phone.accounts.uid = FakeCloud.OTHER_ACCOUNT

        assertEquals(LoginPhase.Done, phone.signIn())

        phone.awaitThat { phone.lastMove() == null }
        assertNull(phone.folderScreen.lastMove.value)
        phone.run(phone.folderScreen) { phone.folderScreen.undoMove(move) }
        assertNull(phone.folderScreen.undoFallback.value)
        assertEquals(4L, phone.folderNamed("Theirs too").parentId)
    }

    // Something cannot be sent

    @Test
    fun offline_it_names_the_number_and_cancel_keeps_everything() {
        val phone = phoneWith(1, 2)
        cloud.offline = true
        phone.folder("Work")
        phone.edit(2) { it.copy(title = "$SECRET edited") }
        phone.save(mark(3))
        phone.settle()
        val bookmarks = phone.all()
        val folders = phone.allFolders()

        val question = phone.signOut() as Question
        assertEquals(setOf(2L, 3L), question.unsent.bookmarks)
        assertEquals("nothing goes before the answer", bookmarks, phone.all())
        assertNull(phone.answer(lose = false))

        assertTrue(phone.accounts.hasUser())
        assertEquals(bookmarks, phone.all())
        assertEquals(folders, phone.allFolders())
        phone.connect()
        assertEquals(names(1, 2, 3), cloud.bookmarks.keys)
        assertEquals("$SECRET edited", cloud.bookmarks.getValue("2")["title"])
        assertEquals(1, cloud.folders.size)
        assertNothingPrivateInTheLog()
    }

    @Test
    fun sign_out_anyway_loses_only_what_was_not_sent() {
        val phone = phoneWith(1)
        cloud.offline = true
        phone.save(mark(2))
        phone.settle()

        assertEquals(Question(Unsent(setOf(2))), phone.signOut())
        assertEquals(Done, phone.answer(lose = true))

        phone.assertSignedOutAndEmpty()
        assertEquals(emptyList<Long>(), phone.waitingDeletes())
        phone.connect()
        assertEquals(names(1), cloud.bookmarks.keys)
        phone.signIn()
        assertEquals(setOf(1L), phone.ids())
    }

    @Test
    fun a_refused_bookmark_counts_and_the_others_are_sent() {
        val phone = phone()
        cloud.refused = setOf("2")
        listOf(1L, 2L, 3L).forEach { phone.save(mark(it)) }

        assertEquals(Question(Unsent(setOf(2))), phone.signOut())
        assertEquals(names(1, 3), cloud.bookmarks.keys)
        phone.answer(lose = false)
        assertEquals(setOf(1L, 2L, 3L), phone.ids())
    }

    @Test
    fun a_folder_or_a_delete_that_waits_is_named_without_a_number() {
        val phone = phoneWith(1, 2)
        cloud.offline = true
        phone.delete(1)
        phone.messageCloses()
        assertEquals(Question(Unsent(deletes = true)), phone.signOut())
        phone.answer(lose = false)
        val work = phone.folder("Work")

        assertEquals(Question(Unsent(folders = setOf(work), deletes = true)), phone.signOut())
        phone.answer(lose = false)
    }

    @Test
    fun a_delete_that_waits_is_sent_when_the_account_signs_in_again() {
        val phone = phoneWith(1, 2)
        cloud.offline = true
        phone.delete(1)
        phone.messageCloses()
        phone.signOut()
        assertEquals(Done, phone.answer(lose = true))
        phone.assertSignedOutAndEmpty()
        assertEquals(listOf(1L), phone.waitingDeletes())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        cloud.offline = false

        phone.signIn()

        assertEquals(setOf(2L), phone.ids())
        assertEquals(names(2), cloud.bookmarks.keys)
        assertEquals(emptyList<Long>(), phone.waitingDeletes())
    }

    // What is on its way

    @Test
    fun an_upload_on_its_way_ends_at_the_limit_and_writes_nothing_back() {
        val phone = phoneWith(1)
        phone.sendsAtMost(200)
        val slow = CountDownLatch(1).also { cloud.slow = it }
        phone.save(mark(2))
        phone.awaitThat { "2" in cloud.begun }

        assertEquals(Question(Unsent(setOf(2))), phone.signOut())
        phone.account.answer(lose = true)
        phone.awaitThat { phone.account.signOutState.value == Done }
        slow.countDown()
        phone.settle()

        phone.assertSignedOutAndEmpty()
        assertEquals(emptyList<Long>(), phone.waitingDeletes())
    }

    @Test
    fun after_the_limit_cancel_keeps_the_bookmark_and_it_is_sent() {
        val phone = phoneWith(1)
        phone.sendsAtMost(200)
        val slow = CountDownLatch(1).also { cloud.slow = it }
        phone.save(mark(2))
        phone.signOut()
        phone.account.answer(lose = false)
        phone.awaitThat { phone.account.signOutState.value == null }
        slow.countDown()
        phone.settle()

        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertTrue(phone.bookmark(2).synced)
    }

    @Test
    fun a_cloud_delete_on_its_way_writes_nothing_back() {
        val phone = phoneWith(1, 2)
        phone.sendsAtMost(200)
        val slow = CountDownLatch(1).also { cloud.slow = it }
        cloud.begun.clear()
        phone.deleteAtOnce(1)
        phone.awaitThat { "1" in cloud.begun }

        assertEquals(Question(Unsent(deletes = true)), phone.signOut())
        phone.account.answer(lose = true)
        phone.awaitThat { phone.account.signOutState.value == Done }
        slow.countDown()
        phone.settle()

        phone.assertSignedOutAndEmpty()
        phone.signIn()
        assertEquals(setOf(2L), phone.ids())
        assertEquals(names(2), cloud.bookmarks.keys)
    }

    @Test
    fun what_is_saved_while_the_question_shows_is_asked_about_too() {
        val phone = phoneWith(1)
        cloud.offline = true
        phone.save(mark(2))
        assertEquals(Question(Unsent(setOf(2))), phone.signOut())
        runBlocking { phone.bookmarks.saveIfFree(mark(3), isNew = true) }

        phone.account.answer(lose = true)
        phone.awaitThat {
            phone.account.signOutState.value == Question(Unsent(setOf(2, 3)))
        }
        phone.answer(lose = false)

        assertEquals(setOf(1L, 2L, 3L), phone.ids())
    }

    @Test
    fun a_second_tap_does_nothing_and_a_closed_screen_counts_as_cancel() {
        val phone = phoneWith(1)
        cloud.offline = true
        phone.save(mark(2))
        phone.account.signOut()
        phone.signOut()
        val store = ViewModelStore().apply { put("account", phone.account) }

        store.clear()
        phone.settle()

        assertEquals(0, phone.accounts.signOuts)
        assertEquals(setOf(1L, 2L), phone.ids())
        phone.connect()
        assertEquals(names(1, 2), cloud.bookmarks.keys)
    }

    // The app is closed half way

    @Test
    fun closed_while_it_sends_or_asks_everything_is_in_place() {
        val sending = phoneWith(1, file = FILE)
        cloud.slow = CountDownLatch(1)
        sending.save(mark(2))
        sending.account.signOut()
        sending.awaitThat { "2" in cloud.begun }
        sending.close()
        cloud.slow!!.countDown()
        cloud.slow = null
        cloud.offline = true

        val asking = phone(file = FILE)
        asking.settle()
        assertTrue(asking.accounts.hasUser())
        assertEquals(setOf(1L, 2L), asking.ids())
        asking.save(mark(3))
        assertTrue(asking.signOut() is Question)
        asking.close()

        val after = phone(file = FILE)
        after.settle()
        assertTrue(after.accounts.hasUser())
        assertEquals(setOf(1L, 2L, 3L), after.ids())
    }

    @Test
    fun closed_before_the_session_has_ended_the_next_start_ends_it() {
        val before = phoneWith(1, 2, file = FILE)
        before.accounts.signOutFailure = IllegalStateException("closed")
        before.signOut()
        assertEquals(emptySet<Long>(), before.ids())
        before.close()

        val after = phone(file = FILE)
        after.connect()

        after.assertSignedOutAndEmpty()
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        after.signIn()
        assertEquals(setOf(1L, 2L), after.ids())
        after.close()
        val later = phone(file = FILE)
        later.settle()
        assertTrue("a finished sign-in stays", later.accounts.hasUser())
    }

    // A session that ends by itself, and another account

    @Test
    fun a_session_that_ends_by_itself_deletes_nothing_and_its_account_gets_no_question() {
        val phone = phoneWith(1)
        cloud.offline = true
        phone.save(mark(2))
        phone.settle()
        phone.accounts.signOut()
        assertEquals(setOf(1L, 2L), phone.ids())
        cloud.offline = false

        assertEquals(LoginPhase.Done, phone.signIn())

        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
    }

    @Test
    fun another_account_takes_the_place_of_the_first_when_nothing_would_be_lost() {
        val phone = phoneWith(1, 2)
        phone.folder("Work")
        phone.settle()
        putOther(7)
        phone.accounts.signOut()
        phone.accounts.uid = FakeCloud.OTHER_ACCOUNT

        assertEquals(LoginPhase.Done, phone.signIn())

        assertEquals(setOf(7L), phone.ids())
        assertEquals(listOf("home"), phone.allFolders().map { it.name })
        assertEquals(names(7), cloud.otherBookmarks.keys)
        assertTrue(cloud.otherFolders.isEmpty())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(emptyList<Long>(), phone.waitingDeletes())
    }

    /** A phone of the first account that ended by itself, with bookmark 2 not sent. */
    private fun leftBehind(file: String? = null): Phone {
        val phone = phoneWith(1, file = file)
        cloud.offline = true
        phone.save(mark(2))
        phone.settle()
        cloud.offline = false
        phone.accounts.signOut()
        putOther(7)
        return phone
    }

    @Test
    fun another_account_is_asked_first_and_cancel_keeps_the_bookmarks_for_the_first() {
        val phone = leftBehind()

        val question = phone.signInAs(FakeCloud.OTHER_ACCOUNT)
        assertEquals(Question(Unsent(setOf(2)), otherAccount = true), question)
        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(LoginPhase.Ready, phone.answerSignIn(lose = false))

        assertFalse(phone.accounts.hasUser())
        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(7), cloud.otherBookmarks.keys)
        phone.accounts.uid = "uid-1"
        phone.signIn()
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(setOf(1L, 2L), phone.ids())
    }

    @Test
    fun another_account_loads_after_the_answer_and_gets_nothing_of_the_first() {
        val phone = leftBehind()

        phone.signInAs(FakeCloud.OTHER_ACCOUNT)
        assertEquals(LoginPhase.Done, phone.answerSignIn(lose = true))

        assertEquals(setOf(7L), phone.ids())
        assertEquals(names(7), cloud.otherBookmarks.keys)
        assertEquals(names(1), cloud.bookmarks.keys)
    }

    @Test
    fun when_the_other_account_cannot_be_loaded_everything_stays() {
        val phone = leftBehind()
        cloud.unreadable = "${FakeCloud.OTHER_ACCOUNT}/Bookmarks"

        phone.signInAs(FakeCloud.OTHER_ACCOUNT)
        assertEquals(LoginPhase.Failed, phone.answerSignIn(lose = true))

        assertFalse(phone.accounts.hasUser())
        assertEquals(setOf(1L, 2L), phone.ids())
    }

    @Test
    fun closed_while_the_other_account_is_asked_the_next_start_is_signed_out_with_everything() {
        val before = leftBehind(FILE)
        before.signInAs(FakeCloud.OTHER_ACCOUNT)
        before.close()
        // A closed app does not take the end of its question as an answer.
        assertTrue(before.accounts.hasUser())

        val after = phone(file = FILE)
        after.accounts.uid = FakeCloud.OTHER_ACCOUNT
        after.connect()

        assertFalse(after.accounts.hasUser())
        assertEquals(setOf(1L, 2L), after.ids())
        assertEquals(names(7), cloud.otherBookmarks.keys)
    }

    private fun assertNothingPrivateInTheLog() {
        ShadowLog.getLogs().filter { it.tag.startsWith("Tassel") }.forEach { line ->
            for (text in listOf(FakeCloud.PRIVATE, SECRET, "site.example", "uid-1", "Work")) {
                assertFalse(line.msg, text in line.msg || text in line.throwable?.message.orEmpty())
            }
        }
    }

    private companion object {
        const val FILE = "cloud-sign-out-test.db"
        const val SECRET = "a private title"
    }
}

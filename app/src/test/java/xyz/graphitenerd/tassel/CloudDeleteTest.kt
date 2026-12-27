package xyz.graphitenerd.tassel

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import xyz.graphitenerd.tassel.model.SmartCollection
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionViewModel
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.screens.share.PageDetails
import xyz.graphitenerd.tassel.screens.share.SharePhase
import xyz.graphitenerd.tassel.screens.share.ShareViewModel

/**
 * A delete reaches the cloud once its Undo has passed, whatever the connection does, and a sign-in
 * brings nothing back that was deleted here or elsewhere. The screens' own code and the app's
 * repositories, sign-in and cloud code run; [FakeCloud] stands in for Firestore.
 */
@RunWith(AndroidJUnit4::class)
class CloudDeleteTest {
    private val cloud = FakeCloud()
    private val phones = mutableListOf<Phone>()

    private fun phone(
        signedIn: Boolean = false,
        file: String? = null,
        driver: SQLiteDriver = AndroidSQLiteDriver()
    ) = Phone(cloud, signedIn, file, driver).also { phones += it }

    /** A signed-in phone whose bookmarks [ids] are in the cloud. */
    private fun phoneWith(vararg ids: Long, file: String? = null): Phone {
        val phone = phone(signedIn = true, file = file)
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

    private fun mark(id: Long, link: String = "https://site.example/$id", folderId: Long = 1) =
        Bookmark(
            id = id,
            rawUrl = link,
            url = link,
            title = "$SECRET $id",
            folderId = folderId,
            creationDate = 1_000 + id
        )

    private fun fields(id: Long, vararg fields: Pair<String, Any?>) = arrayOf(
        "id" to id,
        "rawUrl" to "https://site.example/$id",
        "title" to "$SECRET $id",
        "folderId" to 1L,
        "creationDate" to 1_000 + id,
        *fields
    )

    private fun putMark(id: Long, vararg fields: Pair<String, Any?>) =
        cloud.putBookmark(id, *fields(id, *fields))

    private fun names(vararg ids: Long) = ids.map { "$it" }.toSet()

    private fun Phone.ids() = all().map { it.id }.toSet()

    private fun Phone.signInAgain() {
        accounts.signOut()
        assertEquals(LoginPhase.Done, signIn())
    }

    // The delete and its Undo

    @Test
    fun a_deleted_bookmark_leaves_the_cloud_once_its_undo_has_passed_and_does_not_come_back() {
        val phone = phoneWith(1, 2)
        phone.delete(1)
        phone.connect()
        assertEquals("the message still offers Undo", names(1, 2), cloud.bookmarks.keys)

        phone.messageCloses()
        phone.settle()

        assertEquals(names(2), cloud.bookmarks.keys)
        phone.signInAgain()
        assertEquals(setOf(2L), phone.ids())
        val other = phone()
        other.signIn()
        assertEquals(setOf(2L), other.ids())
    }

    @Test
    fun an_undo_keeps_the_cloud_copy_and_the_bookmark_as_it_was() {
        val phone = phoneWith(1, 2)
        val before = phone.bookmark(1)
        phone.delete(1)

        phone.undo()
        phone.messageCloses()
        phone.connect()

        assertEquals(before, phone.bookmark(1))
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        phone.signInAgain()
        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
    }

    @Test
    fun a_second_delete_ends_the_undo_of_the_first() {
        val phone = phoneWith(1, 2, 3)
        phone.delete(1)
        phone.delete(2)
        phone.settle()
        assertEquals(names(2, 3), cloud.bookmarks.keys)

        phone.undo()
        phone.connect()

        assertEquals(setOf(2L, 3L), phone.ids())
        assertEquals(names(2, 3), cloud.bookmarks.keys)
    }

    @Test
    fun an_app_closed_while_the_message_shows_deletes_at_its_next_start() {
        val before = phoneWith(1, 2, file = FILE)
        before.delete(1)
        before.settle()
        before.close()
        assertEquals(names(1, 2), cloud.bookmarks.keys)

        val after = phone(signedIn = true, file = FILE)
        after.connect()

        assertEquals(names(2), cloud.bookmarks.keys)
        after.signInAgain()
        assertEquals(setOf(2L), after.ids())
    }

    @Test
    fun a_delete_made_offline_is_sent_later_also_after_the_app_was_closed() {
        val before = phoneWith(1, 2, file = FILE)
        cloud.offline = true
        before.delete(1)
        before.messageCloses()
        before.settle()
        before.close()
        assertEquals(names(1, 2), cloud.bookmarks.keys)

        phone(signedIn = true, file = FILE).connect()

        assertEquals(names(2), cloud.bookmarks.keys)
    }

    @Test
    fun a_delete_made_signed_out_is_sent_after_the_sign_in_and_nothing_comes_back() {
        val phone = phoneWith(1, 2)
        phone.accounts.signOut()
        phone.delete(1)
        phone.messageCloses()

        phone.signIn()

        assertEquals(setOf(2L), phone.ids())
        assertEquals(names(2), cloud.bookmarks.keys)
    }

    @Test
    fun a_sign_in_while_the_message_shows_brings_nothing_back_and_undo_still_works() {
        val phone = phoneWith(1, 2)
        phone.accounts.signOut()
        phone.delete(1)

        phone.signIn()
        assertEquals(setOf(2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)

        phone.undo()
        phone.settle()
        phone.signInAgain()
        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
    }

    @Test
    fun an_upload_that_began_before_the_delete_does_not_put_the_bookmark_back() {
        val phone = phone(signedIn = true)
        cloud.slow = CountDownLatch(1)
        phone.save(mark(1))
        phone.awaitThat { cloud.begun.isNotEmpty() }
        phone.deleteAtOnce(1)
        phone.awaitThat { phone.ids().isEmpty() }

        cloud.slow!!.countDown()
        phone.settle()

        assertTrue(cloud.bookmarks.isEmpty())
        phone.signInAgain()
        assertTrue(phone.ids().isEmpty())
    }

    @Test
    fun a_refused_delete_stays_stored_and_does_not_hold_back_the_others() {
        val phone = phoneWith(1, 2, 3)
        cloud.refused = names(1)
        phone.delete(1, 2)
        phone.messageCloses()
        phone.settle()
        assertEquals(names(1, 3), cloud.bookmarks.keys)
        phone.signInAgain()
        assertEquals(setOf(3L), phone.ids())
        assertNothingPrivateInTheLog("A delete did not reach the cloud: PERMISSION_DENIED")

        cloud.refused = emptySet()
        phone.connect()

        assertEquals(names(3), cloud.bookmarks.keys)
    }

    @Test
    fun a_bookmark_that_was_never_sent_is_not_sent_after_its_delete() {
        val phone = phone()
        phone.save(mark(1))
        phone.save(mark(2))
        phone.delete(1)
        phone.messageCloses()

        phone.signIn()

        assertEquals(names(2), cloud.bookmarks.keys)
        assertEquals(setOf(2L), phone.ids())
    }

    @Test
    fun a_link_that_the_cloud_has_under_two_ids_is_deleted_under_both() {
        val link = "https://twice.example/"
        putMark(1, "rawUrl" to link)
        putMark(2, "rawUrl" to link)
        putMark(3)
        val phone = phone()
        phone.signIn()

        phone.delete(phone.byLink(link).id)
        phone.messageCloses()
        phone.settle()

        assertEquals(names(3), cloud.bookmarks.keys)
        phone.signInAgain()
        assertEquals(setOf(3L), phone.ids())
    }

    @Test
    fun a_link_saved_again_after_its_delete_stays() {
        val phone = phoneWith(1)
        val link = phone.bookmark(1).rawUrl
        phone.delete(1)
        phone.save(mark(9, link = link).copy(creationDate = System.currentTimeMillis()))
        phone.messageCloses()
        phone.settle()

        assertEquals(names(9), cloud.bookmarks.keys)
        phone.signInAgain()
        assertEquals(setOf(9L), phone.ids())
    }

    @Test
    fun an_edit_made_elsewhere_after_the_delete_wins_over_it() {
        putMark(1)
        putMark(2)
        val one = phone()
        val two = phone()
        one.signIn()
        two.signIn()
        cloud.offline = true
        two.edit(2) { it.copy(title = "Before the delete") }
        two.settle()
        one.delete(1, 2)
        one.messageCloses()
        one.settle()
        cloud.offline = false
        two.edit(1) { it.copy(title = "After the delete") }
        two.settle()

        one.connect()

        assertEquals(names(1), cloud.bookmarks.keys)
        assertEquals("After the delete", cloud.bookmarks.getValue("1")["title"])
        assertEquals(listOf("After the delete"), one.all().map { it.title })
    }

    @Test
    fun a_screen_that_is_gone_for_good_lets_its_delete_stand() {
        val phone = phoneWith(1, 2)
        val store = ViewModelStore().apply { put("recents", phone.recents) }
        phone.delete(1)
        phone.settle()
        assertEquals(names(1, 2), cloud.bookmarks.keys)

        store.clear()
        phone.settle()

        assertEquals(names(2), cloud.bookmarks.keys)
    }

    @Test
    fun an_undo_that_fails_brings_nothing_back_says_so_and_can_be_tried_again() {
        val driver = CountingDriver()
        val phone = phone(signedIn = true, driver = driver)
        val work = phone.folder("Work")
        phone.save(mark(1, folderId = work))
        phone.save(mark(2))
        phone.settle()
        phone.deleteInFolders(listOf(work), listOf(2))
        // The folder is back by then, and the bookmarks are not.
        driver.failOn = "DELETE FROM waiting_delete"
        phone.undoInFolders()
        driver.failOn = null
        assertEquals(setOf(1L), phone.ids())
        assertEquals(listOf(1L), phone.allFolders().map { it.id })
        assertTrue(phone.folderScreen.deleteNotice.value!!.undoFailed)
        phone.connect()
        assertEquals("nothing is sent yet", names(1, 2), cloud.bookmarks.keys)

        phone.undoInFolders()
        phone.settle()

        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(work, phone.bookmark(1).folderId)
        assertEquals(names(work), cloud.folders.keys)
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
        assertNothingPrivateInTheLog("An undo failed: SQLException")
    }

    @Test
    fun a_large_delete_and_its_undo_are_one_step_each() {
        val driver = CountingDriver()
        val phone = phone(driver = driver)
        (1L..300L).forEach { runBlocking { phone.bookmarks.addBookmark(mark(it)) } }
        val ids = (1L..200L).toList()
        phone.selectInFolders(emptyList(), ids)
        val screen = phone.folderScreen
        driver.clear()

        phone.run(screen) { screen.deleteSelectedItems() }
        assertEquals(100, phone.all().size)
        assertEquals(1, driver.count("DELETE FROM bookmark "))
        assertEquals(1, driver.count("INSERT OR REPLACE INTO waiting_delete"))
        driver.clear()
        phone.undoInFolders()

        assertEquals(300, phone.all().size)
        // The nested ones and those of the database library included; 200 rows took 380 before.
        val transactions = driver.count("BEGIN")
        assertTrue("$transactions transactions", transactions <= 6)
    }

    // Every place that deletes

    @Test
    fun a_smart_collection_deletes_in_the_cloud_too() {
        val phone = phoneWith(1, 2, 3, 4)
        val model = SmartCollectionViewModel(
            phone.bookmarks,
            phone.folders,
            Dispatchers.IO,
            SavedStateHandle(),
            SmartCollection.ReadLater.id
        )
        phone.run(model) { model.deleteBookmark(phone.bookmark(1)) }
        phone.run(model) { model.deleteSelected(listOf(2, 3)) }
        phone.settle()

        assertEquals(names(2, 3, 4), cloud.bookmarks.keys)
        assertEquals(setOf(4L), phone.ids())
    }

    @Test
    fun a_folder_deletes_a_swiped_bookmark_and_a_selection_in_the_cloud_too() {
        val phone = phoneWith(1, 2, 3)
        val screen = phone.folderScreen
        phone.run(screen) { screen.deleteBookmark(phone.bookmark(1)) }
        phone.deleteInFolders(emptyList(), listOf(2))
        phone.settle()
        assertEquals(names(2, 3), cloud.bookmarks.keys)

        phone.messageClosesInFolders()
        phone.settle()
        assertEquals(names(3), cloud.bookmarks.keys)
    }

    @Test
    fun undo_on_the_share_card_takes_the_cloud_copy_back_too() {
        val phone = phone(signedIn = true)
        val handle = SavedStateHandle()
        val card = ShareViewModel(
            phone.bookmarks,
            phone.folders,
            PageDetails(phone.bookmarks) { null },
            Dispatchers.IO,
            CoroutineScope(Dispatchers.IO),
            handle
        )
        card.start("https://shared.example/", null)
        phone.awaitThat { card.state.value.phase == SharePhase.Saved }
        // The connection came back while the card was open, so the new bookmark was sent.
        phone.connect()
        assertEquals(1, cloud.bookmarks.size)

        card.undo()
        phone.awaitThat { phone.ids().isEmpty() }
        phone.settle()

        phone.awaitThat { cloud.bookmarks.isEmpty() }
        phone.signInAgain()
        assertTrue(phone.ids().isEmpty())
    }

    // Folders

    @Test
    fun a_deleted_folder_leaves_the_cloud_after_its_undo_and_its_content_moves_up() {
        val phone = phone(signedIn = true)
        val work = phone.folder("Work")
        val rust = phone.folder("Rust", work)
        phone.save(mark(1, folderId = work))
        phone.settle()
        phone.deleteInFolders(listOf(work))
        phone.connect()
        assertEquals(names(work, rust), cloud.folders.keys)

        phone.messageClosesInFolders()
        phone.settle()

        assertEquals(names(rust), cloud.folders.keys)
        assertEquals(1L, cloud.folders.getValue("$rust")["parentId"])
        assertEquals(1L, cloud.bookmarks.getValue("1")["folderId"])
        phone.signInAgain()
        assertEquals(setOf(1L, rust), phone.allFolders().map { it.id }.toSet())
    }

    @Test
    fun a_folder_and_its_content_deleted_offline_do_not_come_back() {
        val phone = phone(signedIn = true)
        val work = phone.folder("Work")
        phone.save(mark(1, folderId = work))
        phone.save(mark(2))
        phone.settle()
        cloud.offline = true
        phone.folderScreen.refreshScreen(work)
        phone.deleteInFolders(listOf(work), listOf(1))
        phone.messageClosesInFolders()
        phone.settle()
        phone.accounts.signOut()
        cloud.offline = false

        phone.signIn()

        assertEquals(setOf(2L), phone.ids())
        assertEquals(listOf(1L), phone.allFolders().map { it.id })
        assertEquals(names(2), cloud.bookmarks.keys)
        assertTrue(cloud.folders.isEmpty())
    }

    @Test
    fun a_failed_folder_delete_changes_nothing() {
        val driver = CountingDriver()
        val phone = phone(signedIn = true, driver = driver)
        val work = phone.folder("Work")
        phone.folder("Rust", work)
        phone.save(mark(1, folderId = work))
        phone.save(mark(2))
        phone.settle()
        val before = phone.all().toSet() to phone.allFolders()
        driver.failOn = "DELETE FROM `bookmark_folder`"
        phone.selectInFolders(listOf(work), listOf(2))
        phone.run(phone.folderScreen) { phone.folderScreen.deleteSelectedItems() }
        driver.failOn = null

        assertEquals(before, phone.all().toSet() to phone.allFolders())
        assertNull(phone.folderScreen.deleteNotice.value!!.deletion)
        phone.connect()
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(2, cloud.folders.size)
    }

    @Test
    fun undo_puts_a_bookmark_whose_folder_is_gone_in_home() {
        val phone = phone(signedIn = true)
        val work = phone.folder("Work")
        phone.save(mark(1, folderId = work))
        phone.settle()
        phone.delete(1)
        phone.deleteInFolders(listOf(work))
        phone.messageClosesInFolders()
        phone.settle()
        assertTrue(cloud.folders.isEmpty())

        phone.undo()
        phone.settle()

        assertEquals(1L, phone.bookmark(1).folderId)
        assertEquals(1L, cloud.bookmarks.getValue("1")["folderId"])
    }

    // Deleted elsewhere

    @Test
    fun a_bookmark_deleted_on_another_phone_goes_from_this_one_unless_it_changed_here() {
        val phone = phoneWith(1, 2, 3, 4)
        phone.accounts.signOut()
        listOf(1L, 2L, 3L).forEach { cloud.remove("Bookmarks", it) }
        phone.edit(2) { it.copy(title = "Edited") }
        phone.open(phone.bookmark(3))
        phone.save(mark(5))
        phone.settle()

        phone.signIn()

        assertEquals(setOf(2L, 4L, 5L), phone.ids())
        assertEquals(names(2, 4, 5), cloud.bookmarks.keys)
        assertEquals("Edited", phone.bookmark(2).title)
    }

    @Test
    fun a_downloaded_bookmark_that_was_deleted_elsewhere_goes_too() {
        putMark(1)
        putMark(2)
        val phone = phone()
        phone.signIn()
        cloud.remove("Bookmarks", 1)

        phone.signInAgain()

        assertEquals(setOf(2L), phone.ids())
        assertEquals(names(2), cloud.bookmarks.keys)
    }

    @Test
    fun an_open_does_not_bring_back_what_another_phone_deleted() {
        val phone = phoneWith(1, 2)
        cloud.remove("Bookmarks", 1)

        phone.open(phone.bookmark(1))
        phone.settle()

        assertEquals(names(2), cloud.bookmarks.keys)
        phone.signInAgain()
        assertEquals(setOf(2L), phone.ids())
    }

    @Test
    fun nothing_goes_when_the_cloud_holds_no_bookmark_at_all() {
        val phone = phone(signedIn = true)
        val work = phone.folder("Work")
        phone.save(mark(1, folderId = work))
        phone.settle()
        cloud.remove("Bookmarks", 1)
        cloud.remove("Folders", work)

        phone.signInAgain()

        assertEquals(setOf(1L), phone.ids())
        assertEquals(names(1), cloud.bookmarks.keys)
        assertEquals(names(work), cloud.folders.keys)
    }

    @Test
    fun a_bookmark_not_known_to_be_in_the_cloud_stays_and_is_sent() {
        // An update from an older version marks bookmarks as sent, which proves nothing.
        putMark(1)
        val phone = phone()
        runBlocking { phone.bookmarks.addBookmark(mark(2).copy(synced = true)) }

        phone.signIn()

        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
    }

    @Test
    fun a_folder_deleted_elsewhere_goes_too_unless_something_stays_in_it() {
        val phone = phone(signedIn = true)
        val empty = phone.folder("Empty")
        val outer = phone.folder("Outer")
        val inner = phone.folder("Inner", outer)
        val gone = phone.folder("Gone")
        phone.save(mark(1, folderId = gone))
        phone.save(mark(2, folderId = inner))
        phone.save(mark(3))
        phone.settle()
        phone.accounts.signOut()
        listOf(empty, outer, inner, gone).forEach { cloud.remove("Folders", it) }
        listOf(1L, 2L).forEach { cloud.remove("Bookmarks", it) }
        phone.edit(2) { it.copy(title = "Edited") }

        phone.signIn()

        assertEquals(setOf(2L, 3L), phone.ids())
        assertEquals(setOf("home", "Outer", "Inner"), phone.allFolders().map { it.name }.toSet())
        assertEquals(names(outer, inner), cloud.folders.keys)
        assertEquals(inner, cloud.bookmarks.getValue("2")["folderId"])
    }

    @Test
    fun a_connection_that_drops_during_the_download_removes_nothing() {
        val phone = phoneWith(1, 2, 3)
        cloud.remove("Bookmarks", 1)
        phone.accounts.signOut()
        for (collection in listOf("Folders", "Bookmarks")) {
            cloud.unreadable = collection
            assertEquals(LoginPhase.Failed, phone.signIn())
            assertEquals(setOf(1L, 2L, 3L), phone.ids())
        }
        assertNothingPrivateInTheLog()
    }

    // Another account

    @Test
    fun a_delete_waits_for_its_own_account_while_another_one_is_signed_in() {
        val phone = phone(signedIn = true)
        runBlocking { phone.db.folderDao().insertFolder(folderRow(2, "Work")) }
        runBlocking { phone.db.folderDao().insertFolder(folderRow(3, "Kept")) }
        listOf(1L, 2L, 3L).forEach { phone.save(mark(it)) }
        phone.connect()
        cloud.putOtherBookmark(7, *fields(7, "rawUrl" to phone.bookmark(1).rawUrl))
        cloud.putOtherBookmark(8, *fields(8))
        cloud.putOtherFolder(2, "Work", 1)
        phone.delete(1)
        phone.messageCloses()
        phone.settle()
        // Offline, so these deletes wait for the first account.
        cloud.offline = true
        phone.delete(2)
        phone.messageCloses()
        phone.deleteInFolders(listOf(2))
        phone.messageClosesInFolders()
        phone.settle()
        cloud.offline = false
        phone.accounts.signOut()
        cloud.putOtherBookmark(9, *fields(9, "rawUrl" to "https://site.example/2"))

        phone.accounts.uid = FakeCloud.OTHER_ACCOUNT
        phone.signIn()

        // Nothing of the first account was unsent but the deletes, so its rows made room.
        assertEquals(setOf(7L, 8L, 9L), phone.ids())
        assertEquals(names(7, 8, 9), cloud.otherBookmarks.keys)
        assertTrue("2" in cloud.otherFolders)
        assertFalse(phone.allFolders().any { it.name == "Kept" })

        phone.accounts.signOut()
        phone.accounts.uid = "uid-1"
        phone.signIn()
        assertEquals(names(3), cloud.bookmarks.keys)
        assertEquals(setOf(3L), phone.ids())
        assertFalse("2" in cloud.folders)
    }

    private fun folderRow(id: Long, name: String) =
        BookmarkFolder(id = id, name = name, parentId = 1)

    private fun assertNothingPrivateInTheLog(vararg expected: String) {
        val lines = ShadowLog.getLogs().filter { it.tag.startsWith("Tassel") }
        lines.forEach { line ->
            for (text in listOf(FakeCloud.PRIVATE, SECRET, "site.example", "uid-1")) {
                assertFalse(line.msg, text in line.msg || text in line.throwable?.message.orEmpty())
            }
        }
        expected.forEach { line -> assertTrue(line, lines.any { it.msg == line }) }
    }

    private companion object {
        const val FILE = "cloud-delete-test.db"
        const val SECRET = "a private title"
    }
}

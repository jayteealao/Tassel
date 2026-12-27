package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Looper
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.folders.FolderEvent
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
import xyz.graphitenerd.tassel.screens.login.LoginPhase

/**
 * What only the phone has reaches the cloud, and the newest change wins, whatever the connection
 * does. The app's repositories, sign-in and cloud code run; [FakeCloud] stands in for Firestore.
 */
@RunWith(AndroidJUnit4::class)
class CloudSyncTest {
    private val cloud = FakeCloud()
    private val phones = mutableListOf<Phone>()

    private fun phone(
        signedIn: Boolean = false,
        file: String? = null,
        driver: SQLiteDriver = AndroidSQLiteDriver()
    ) = Phone(cloud, signedIn, file, driver).also { phones += it }

    @After
    fun close() {
        cloud.slow?.countDown()
        phones.forEach { it.close() }
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(FILE)
    }

    private fun mark(
        id: Long,
        link: String = "https://site.example/$id",
        title: String = "Title $id",
        folderId: Long = 1
    ) = Bookmark(
        id = id,
        rawUrl = link,
        url = link,
        title = title,
        folderId = folderId,
        creationDate =
            1_000 + id
    )

    private fun putMark(id: Long, vararg fields: Pair<String, Any?>) = cloud.putBookmark(
        id,
        "id" to id,
        "rawUrl" to "https://site.example/$id",
        "url" to "https://site.example/$id",
        "title" to "Title $id",
        "folderId" to 1L,
        "creationDate" to 1_000 + id,
        "synced" to true,
        *fields
    )

    private fun cloudTitle(id: Long) = cloud.bookmarks[id.toString()]?.get("title")

    private fun cloudFolder(name: String) = cloud.folders.values.single { it["name"] == name }

    // What only the phone has

    @Test
    fun what_was_saved_signed_out_is_in_the_cloud_after_the_sign_in() {
        val phone = phone()
        val work = phone.folder("Work")
        val rust = phone.folder("Rust", work)
        phone.save(mark(1, folderId = rust))
        phone.save(mark(2))
        assertTrue(cloud.bookmarks.isEmpty() && cloud.folders.isEmpty())

        assertEquals(LoginPhase.Done, phone.signIn())

        assertEquals(setOf("1", "2"), cloud.bookmarks.keys)
        assertEquals(setOf(work.toString(), rust.toString()), cloud.folders.keys)
        assertEquals(rust, cloud.bookmarks.getValue("1")["folderId"])
        assertEquals(work, cloudFolder("Rust")["parentId"])
    }

    @Test
    fun what_was_saved_offline_is_in_the_cloud_after_the_connection_returns() {
        val phone = phone(signedIn = true)
        val work = phone.folder("Work")
        phone.settle()
        cloud.offline = true
        val rust = phone.folder("Rust")
        phone.moveFolder(work, rust)
        phone.save(mark(1, folderId = work))
        phone.settle()
        assertEquals(1, cloud.folders.size)

        phone.connect()

        assertEquals(rust, cloudFolder("Work")["parentId"])
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
    }

    @Test
    fun what_waits_is_not_lost_when_the_app_is_closed() {
        cloud.offline = true
        val before = phone(signedIn = true, file = FILE)
        val work = before.folder("Work")
        before.save(mark(1, folderId = work))
        before.settle()
        before.close()

        phone(signedIn = true, file = FILE).connect()

        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
        assertEquals(work, cloudFolder("Work")["id"])
    }

    @Test
    fun a_connection_that_drops_half_way_loses_nothing() {
        val phone = phone()
        (1L..30L).forEach { phone.save(mark(it)) }
        cloud.writesUntilDrop = 7
        phone.signIn()
        assertEquals(7, cloud.bookmarks.size)

        cloud.writesUntilDrop = Int.MAX_VALUE
        phone.connect()

        assertEquals((1L..30L).map { "$it" }.toSet(), cloud.bookmarks.keys)
        assertEquals(30, phone.all().size)
        assertTrue(phone.all().all { it.synced })
    }

    @Test
    fun one_refused_bookmark_or_folder_does_not_hold_back_the_others_and_is_not_called_sent() {
        val phone = phone()
        val refused = phone.folder(SECRET)
        phone.folder("Work")
        cloud.refused = setOf("2", refused.toString())
        (1L..3L).forEach { phone.save(mark(it, title = SECRET)) }

        phone.signIn()

        assertEquals(setOf("1", "3"), cloud.bookmarks.keys)
        assertEquals(listOf(2L), phone.all().filterNot { it.synced }.map { it.id })
        assertEquals("Work", cloud.folders.values.single()["name"])
        assertFalse(phone.folderNamed(SECRET).synced)
        assertNothingPrivateInTheLog(
            "A bookmark did not reach the cloud: PERMISSION_DENIED",
            "A folder did not reach the cloud: PERMISSION_DENIED"
        )
    }

    @Test
    fun a_bookmark_marked_as_sent_that_the_cloud_does_not_have_is_sent() {
        // An update from the first version of the app marks every bookmark as sent.
        val phone = phone()
        runBlocking { phone.bookmarks.addBookmark(mark(1).copy(synced = true)) }

        phone.signIn()

        assertEquals("Title 1", cloudTitle(1))
        assertEquals("Title 1", phone.bookmark(1).title)
    }

    // Folders

    @Test
    fun a_folder_whose_number_another_folder_has_in_the_cloud_gets_a_new_one() {
        cloud.putFolder(2, "Recipes", 1)
        cloud.putFolder(3, "Bread", 2)
        putMark(9, "folderId" to 3L)
        val phone = phone()
        runBlocking {
            phone.folders.insertFolder(folderRow(2, "Work", 1))
            phone.folders.insertFolder(folderRow(3, "Rust", 2))
        }
        phone.save(mark(1, folderId = 2))
        phone.save(mark(2, folderId = 3))

        assertEquals(LoginPhase.Done, phone.signIn())

        val work = phone.folderNamed("Work")
        val rust = phone.folderNamed("Rust")
        assertEquals(1L, work.parentId)
        assertEquals(work.id, rust.parentId)
        assertEquals(
            listOf(work.id, rust.id, 3L),
            listOf(1L, 2L, 9L).map {
                phone.bookmark(it).folderId
            }
        )
        assertEquals(2L, phone.folderNamed("Recipes").id)
        assertEquals(
            setOf("Recipes", "Bread", "Work", "Rust"),
            cloud.folders.values.map {
                it["name"]
            }.toSet()
        )
        assertEquals("Recipes", cloud.folders.getValue("2")["name"])
        assertEquals("Bread", cloud.folders.getValue("3")["name"])
        assertEquals(work.id, cloudFolder("Rust")["parentId"])
        assertEquals(work.id, cloud.bookmarks.getValue("1")["folderId"])
        assertEquals(rust.id, cloud.bookmarks.getValue("2")["folderId"])
        assertEquals(3L, cloud.bookmarks.getValue("9")["folderId"])
    }

    @Test
    fun a_clash_is_solved_too_when_the_phone_was_signed_in_all_along() {
        // The app was updated while signed in, so no sign-in looks at the folders of the cloud.
        cloud.putFolder(2, "Recipes", 1)
        val phone = phone(signedIn = true)
        runBlocking {
            phone.db.folderDao().insertFolder(folderRow(2, "Work", 1))
            phone.db.bookmarkDao().addBookmark(mark(1, folderId = 2).copy(synced = true))
        }

        phone.connect()

        assertEquals("Recipes", cloud.folders.getValue("2")["name"])
        assertNotEquals(2L, cloudFolder("Work")["id"])
        assertEquals(cloudFolder("Work")["id"], cloud.bookmarks.getValue("1")["folderId"])
    }

    @Test
    fun the_same_folder_keeps_its_number() {
        cloud.putFolder(2, "Work", 1)
        val phone = phone()
        runBlocking { phone.folders.insertFolder(folderRow(2, "Work", 1)) }
        phone.save(mark(1, folderId = 2))

        phone.signIn()

        assertEquals(setOf("2"), cloud.folders.keys)
        assertEquals(2L, phone.folderNamed("Work").id)
        assertEquals(2L, cloud.bookmarks.getValue("1")["folderId"])
    }

    @Test
    fun a_folder_moved_offline_stays_the_same_folder_and_keeps_its_place() {
        val phone = phone(signedIn = true)
        val work = phone.folder("Work")
        val rust = phone.folder("Rust")
        phone.settle()
        cloud.offline = true
        phone.moveFolder(rust, work)
        phone.settle()
        phone.account.signOut()
        cloud.offline = false

        phone.signIn()

        assertEquals(work, phone.folderNamed("Rust").parentId)
        assertEquals(work, cloudFolder("Rust")["parentId"])
        assertEquals(2, cloud.folders.size)
    }

    @Test
    fun two_phones_make_folders_that_do_not_overwrite_each_other() {
        val one = phone(signedIn = true)
        val two = phone(signedIn = true)
        one.folder("Work")
        two.folder("Recipes")
        one.settle()
        two.settle()

        assertEquals(setOf("Work", "Recipes"), cloud.folders.values.map { it["name"] }.toSet())
    }

    @Test
    fun undoing_the_delete_of_folders_brings_the_same_folders_back() {
        val phone = phone(signedIn = true)
        val work = phone.folder("Work")
        val rust = phone.folder("Rust", work)
        phone.save(mark(1, folderId = work))
        phone.save(mark(2, folderId = rust))
        phone.settle()
        val before = phone.allFolders()
        val model = FolderViewModel(phone.bookmarks, phone.folders, Dispatchers.IO)
        model.onEvent(FolderEvent.Select(listOf(work, rust), emptyList()))
        phone.awaitThat { model.selection.value.folders.size == 2 }
        model.deleteSelectedItems()
        phone.awaitThat { model.deletedFolders.value.size == 2 }
        phone.settle()
        assertEquals(listOf(1L), phone.allFolders().map { it.id })

        model.undoDelete()
        phone.awaitThat { model.deletedFolders.value.isEmpty() }
        phone.settle()

        assertEquals(before, phone.allFolders())
        assertEquals(listOf(work, rust), listOf(1L, 2L).map { phone.bookmark(it).folderId })
        assertEquals(setOf("$work", "$rust"), cloud.folders.keys)
        assertEquals(work, cloudFolder("Rust")["parentId"])
        assertEquals(
            listOf<Any?>(work, rust),
            listOf("1", "2").map {
                cloud.bookmarks.getValue(it)["folderId"]
            }
        )
    }

    // The newest change wins

    @Test
    fun a_slow_upload_does_not_undo_a_delete_or_an_edit() {
        val phone = phone(signedIn = true)
        cloud.slow = CountDownLatch(1)
        phone.save(mark(1, title = "Old"))
        phone.save(mark(2, title = "Old"))
        phone.awaitThat { cloud.begun.isNotEmpty() }
        runBlocking { phone.bookmarks.deleteBookmark(listOf(phone.bookmark(1))) }
        phone.edit(2) { it.copy(title = "New") }

        cloud.slow!!.countDown()
        phone.settle()

        assertEquals(listOf(2L to "New"), phone.all().map { it.id to it.title })
        assertEquals("New", cloudTitle(2))
        assertTrue(phone.bookmark(2).synced)
    }

    @Test
    fun an_edit_made_signed_out_survives_the_sign_in() {
        putMark(1)
        putMark(2)
        val phone = phone()
        phone.signIn()
        phone.account.signOut()
        phone.edit(1) { it.copy(title = "Edited") }
        phone.edit(2) { it.copy(rawUrl = "https://new.example/", url = "https://new.example/") }

        phone.signIn()

        assertEquals("Edited", phone.bookmark(1).title)
        assertEquals("Edited", cloudTitle(1))
        assertEquals("https://new.example/", phone.bookmark(2).rawUrl)
        assertEquals("https://new.example/", cloud.bookmarks.getValue("2")["rawUrl"])
        assertEquals(2, phone.all().size)
    }

    @Test
    fun a_newer_change_in_the_cloud_replaces_an_older_one_that_waits() {
        val phone = phone()
        phone.save(mark(1, title = "Mine"))
        val later = System.currentTimeMillis() + 60_000
        cloud.putFolder(5, "Work", 1)
        putMark(
            1, "title" to "Theirs", "changedAt" to later, "folderId" to 5L,
            "rawUrl" to "https://moved.example/",
            "read" to true, "favorite" to true, "openCount" to 4L, "lastOpened" to 77L
        )

        phone.signIn()

        val stored = phone.all().single()
        assertEquals("Theirs", stored.title)
        assertEquals(5L, stored.folderId)
        assertEquals("https://moved.example/", stored.rawUrl)
        assertEquals(
            listOf(true, true, 4, 77L),
            listOf(stored.isRead, stored.isFavorite, stored.openCount, stored.lastOpened)
        )
        assertEquals("Theirs", cloudTitle(1))
    }

    @Test
    fun an_older_edit_that_arrives_late_does_not_undo_the_newer_one_of_another_phone() {
        putMark(1)
        val one = phone()
        val two = phone()
        one.signIn()
        two.signIn()
        cloud.offline = true
        one.edit(1) { it.copy(title = "First") }
        one.settle()
        cloud.offline = false
        two.edit(1) { it.copy(title = "Second") }
        two.settle()

        one.connect()

        assertEquals("Second", cloudTitle(1))
        assertEquals("Second", one.bookmark(1).title)
    }

    @Test
    fun a_sign_in_keeps_the_marks_of_the_phone() {
        val phone = phone(signedIn = true)
        phone.save(mark(1).copy(isFavorite = true))
        phone.settle()
        phone.open(phone.bookmark(1))
        phone.open(phone.bookmark(1))
        phone.settle()
        val before = phone.bookmark(1)
        phone.account.signOut()

        phone.signIn()

        val after = phone.bookmark(1)
        assertEquals(
            listOf(true, true, 2, before.lastOpened),
            listOf(after.isRead, after.isFavorite, after.openCount, after.lastOpened)
        )
        val sent = cloud.bookmarks.getValue("1")
        assertEquals(
            listOf<Any?>(true, true, 2L, before.lastOpened),
            listOf("read", "favorite", "openCount", "lastOpened").map {
                sent[it]
            }
        )
    }

    @Test
    fun an_open_never_beats_a_newer_edit_and_both_are_kept() {
        putMark(1, "openCount" to 1L)
        val one = phone()
        val two = phone()
        one.signIn()
        two.signIn()
        cloud.offline = true
        one.open(one.bookmark(1))
        one.settle()
        cloud.offline = false
        two.edit(1) { it.copy(title = "Edited") }
        two.settle()

        one.connect()

        assertEquals("Edited", cloudTitle(1))
        assertEquals("Edited", one.bookmark(1).title)
        assertEquals(2, one.bookmark(1).openCount)
        assertEquals(2L, cloud.bookmarks.getValue("1")["openCount"])
        assertEquals(true, cloud.bookmarks.getValue("1")["read"])
    }

    @Test
    fun without_a_time_on_either_side_the_one_that_waits_wins() {
        putMark(1, "title" to "Cloud")
        putMark(2, "title" to "Cloud")
        val phone = phone()
        runBlocking {
            phone.bookmarks.addBookmark(mark(1, title = "Phone").copy(synced = false))
            phone.bookmarks.addBookmark(mark(2, title = "Phone").copy(synced = true))
        }

        phone.signIn()

        assertEquals(listOf("Phone", "Cloud"), listOf(1L, 2L).map { phone.bookmark(it).title })
        assertEquals(listOf("Phone", "Cloud"), listOf(1L, 2L).map { cloudTitle(it) })
    }

    @Test
    fun a_link_saved_twice_is_one_bookmark_with_the_newest_change() {
        val link = "https://twice.example/"
        putMark(1, "rawUrl" to link, "title" to "Newer", "changedAt" to 9_000L)
        putMark(2, "rawUrl" to link, "title" to "Older", "changedAt" to 8_000L)
        val phone = phone()
        phone.signIn()
        assertEquals(listOf("Newer"), phone.all().map { it.title })

        // Saved here too before this phone knew the account: no third document.
        phone.account.signOut()
        val other = phone()
        other.save(mark(3, link = link, title = "Newest"))
        other.signIn()

        assertEquals("Newest", other.all().single().title)
        assertEquals(setOf("1", "2"), cloud.bookmarks.keys)
        val third = phone()
        third.signIn()
        assertEquals("Newest", third.all().single().title)
    }

    @Test
    fun a_cloud_bookmark_in_an_unknown_folder_shows_in_home_and_keeps_its_place_in_the_cloud() {
        putMark(1)
        putMark(2, "folderId" to 404L)
        cloud.putFolder(6, "Lost", 405)
        putMark(3, "folderId" to 6L)
        val phone = phone()

        phone.signIn()

        assertEquals(listOf(1L, 1L, 6L), listOf(1L, 2L, 3L).map { phone.bookmark(it).folderId })
        assertEquals(404L, cloud.bookmarks.getValue("2")["folderId"])
        assertEquals(1L, phone.folderNamed("Lost").parentId)
    }

    // The sign-in

    @Test
    fun a_sign_in_that_cannot_load_the_folders_or_the_bookmarks_is_not_done() {
        putMark(1)
        for (collection in listOf("Folders", "Bookmarks")) {
            cloud.unreadable = collection
            val phone = phone()
            phone.save(mark(2))

            assertEquals(LoginPhase.Failed, phone.signIn())
            assertFalse(phone.account.signedIn.value)
            assertEquals(listOf(2L), phone.all().map { it.id })

            cloud.unreadable = null
            assertEquals(LoginPhase.Done, phone.signIn())
            assertEquals(setOf(1L, 2L), phone.all().map { it.id }.toSet())
        }
        assertNothingPrivateInTheLog()
    }

    @Test
    fun downloaded_bookmarks_are_converted_off_the_main_thread() {
        putMark(1)
        phone().signIn()

        assertTrue(cloud.readOn.isNotEmpty())
        assertFalse(cloud.readOn.toString(), Looper.getMainLooper().thread in cloud.readOn)
    }

    @Test
    fun a_download_is_stored_in_batches() {
        (1L..600L).forEach { putMark(it) }
        val driver = CountingDriver()
        val phone = phone(driver = driver)
        driver.clear()

        phone.signIn()

        assertEquals(600, phone.all().size)
        val transactions = driver.count("BEGIN")
        assertTrue("$transactions transactions", transactions < 30)
    }

    private fun assertNothingPrivateInTheLog(vararg expected: String) {
        val lines = ShadowLog.getLogs().filter { it.tag.startsWith("Tassel") }
        lines.forEach { line ->
            for (text in listOf(FakeCloud.PRIVATE, SECRET, "site.example", "uid-1")) {
                assertFalse(line.msg, text in line.msg || text in line.throwable?.message.orEmpty())
            }
        }
        expected.forEach { line -> assertTrue(line, lines.any { it.msg == line }) }
    }

    private fun folderRow(id: Long, name: String, parentId: Long) =
        BookmarkFolder(id = id, name = name, parentId = parentId)

    private companion object {
        const val FILE = "cloud-sync-test.db"
        const val SECRET = "a private title"
    }
}

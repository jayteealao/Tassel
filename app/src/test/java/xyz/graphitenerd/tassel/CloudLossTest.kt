package xyz.graphitenerd.tassel

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FIRST_RANDOM_FOLDER_ID
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.screens.SignOutUiState.Done
import xyz.graphitenerd.tassel.screens.SignOutUiState.Question
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.screens.share.PageDetails
import xyz.graphitenerd.tassel.screens.share.SharePhase
import xyz.graphitenerd.tassel.screens.share.ShareViewModel

/**
 * Orders of events in which the sync could lose a bookmark or bring a deleted one back: a second
 * phone that this one has not heard of, an update, an upload that was cut off, and refusals.
 */
@RunWith(AndroidJUnit4::class)
class CloudLossTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cloud = FakeCloud()
    private val phones = mutableListOf<Phone>()

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        context.getDatabasePath(FILE),
        AndroidSQLiteDriver(),
        AppDatabase::class
    )

    @Before
    fun clean() {
        context.deleteDatabase(FILE)
    }

    @After
    fun close() {
        cloud.slow?.countDown()
        phones.forEach { it.close() }
        context.deleteDatabase(FILE)
    }

    private fun phone(signedIn: Boolean = true, file: String? = null) =
        Phone(cloud, signedIn, file).also { phones += it }

    private fun link(id: Long) = "https://site.example/$id"

    private fun mark(id: Long, title: String = "Title $id", folderId: Long = 1) = Bookmark(
        id = id,
        rawUrl = link(id),
        title = title,
        folderId = folderId,
        creationDate = 1_000 + id
    )

    /** A bookmark that an earlier version of the app marked as sent. */
    private fun oldMark(id: Long, title: String = "Title $id", folderId: Long = 1) =
        mark(id, title, folderId).copy(synced = true)

    private fun Phone.putFolder(id: Long, name: String) = runBlocking {
        db.folderDao().insertFolder(BookmarkFolder(id = id, name = name, parentId = 1))
    }

    private fun putMark(id: Long, vararg fields: Pair<String, Any?>) = cloud.putBookmark(
        id,
        "id" to id,
        "rawUrl" to link(id),
        "title" to "Title $id",
        "folderId" to 1L,
        "creationDate" to 1_000 + id,
        *fields
    )

    private fun names(vararg ids: Long) = ids.map { "$it" }.toSet()

    private fun Phone.ids() = all().map { it.id }.toSet()

    private fun Phone.signInAgain() {
        accounts.signOut()
        assertEquals(LoginPhase.Done, signIn())
    }

    // A link that another phone saved, and this one has not seen

    /** The document of the other phone, which this one does not know. */
    private fun putTheirs() =
        putMark(THEIRS, "rawUrl" to LINK, "title" to "Theirs", "changedAt" to 2_000L)

    private fun assertTheirsIsLeft() {
        assertEquals(names(THEIRS), cloud.bookmarks.keys)
        assertEquals("Theirs", cloud.bookmarks.getValue("$THEIRS")["title"])
    }

    /** Where the share cards do their work, as it goes on when a card is closed. */
    private val cardWork = CoroutineScope(SupervisorJob() + cloud.work)

    private fun Phone.share(): ShareViewModel {
        val card = ShareViewModel(
            bookmarks,
            folders,
            PageDetails(bookmarks) { null },
            cloud.work,
            cardWork,
            SavedStateHandle()
        )
        card.start(LINK, null)
        awaitThat { card.state.value.phase == SharePhase.Saved }
        return card
    }

    private fun Phone.undo(card: ShareViewModel) {
        card.undo()
        awaitThat { all().isEmpty() && waitingDeletes().isNotEmpty() }
    }

    @Test
    fun undo_of_a_share_before_the_upload_leaves_the_copy_of_another_phone() {
        val phone = phone()
        putTheirs()
        cloud.offline = true
        phone.undo(phone.share())

        phone.connect()

        assertTheirsIsLeft()
    }

    @Test
    fun undo_of_a_share_after_the_upload_leaves_the_copy_of_another_phone() {
        val phone = phone()
        putTheirs()
        val card = phone.share()
        phone.connect()
        assertEquals(2, cloud.bookmarks.size)

        card.undo()
        phone.awaitThat { phone.all().isEmpty() }

        phone.awaitThat { cloud.bookmarks.size == 1 }
        phone.settle()
        assertTheirsIsLeft()
    }

    @Test
    fun undo_of_a_share_after_a_download_leaves_the_copy_of_another_phone() {
        val phone = phone()
        putTheirs()
        val card = phone.share()
        phone.connect()
        phone.signInAgain()
        // Theirs was there first, so it stays when the new save is taken back.
        assertEquals("Theirs", phone.all().single().title)

        card.undo()

        phone.awaitThat { cloud.bookmarks.size == 1 }
        assertEquals("Theirs", phone.all().single().title)
        phone.settle()
        assertTheirsIsLeft()
    }

    @Test
    fun a_delete_before_the_upload_leaves_the_copy_of_another_phone() {
        val phone = phone()
        putTheirs()
        cloud.offline = true
        phone.save(mark(1).copy(rawUrl = LINK))
        phone.deleteForGood(1)
        phone.settle()

        phone.connect()

        assertTheirsIsLeft()
    }

    @Test
    fun a_delete_after_the_own_upload_leaves_the_copy_of_another_phone() {
        val phone = phone()
        putTheirs()
        phone.save(mark(1).copy(rawUrl = LINK))
        phone.settle()
        assertEquals(names(1, THEIRS), cloud.bookmarks.keys)

        phone.deleteForGood(1)
        phone.settle()

        assertTheirsIsLeft()
    }

    @Test
    fun a_delete_of_an_edited_link_leaves_the_copy_that_another_phone_has_of_the_new_one() {
        putMark(1)
        val phone = phone(signedIn = false)
        phone.signIn()
        putTheirs()
        phone.edit(1) { it.copy(rawUrl = LINK) }
        phone.settle()

        phone.deleteForGood(1)
        phone.settle()

        assertTheirsIsLeft()
    }

    /**
     * This phone, signed out, has the link as an old bookmark. The other one shares it, and this one
     * signs in: its older bookmark takes the document of the share, and the other does not hear of it.
     * The cloud holds 9 too, as a phone removes nothing when it finds the cloud empty.
     */
    private fun olderBookmarkInTheDocumentOf(sharer: Phone): Pair<Phone, ShareViewModel> {
        putMark(9)
        val phone = phone(signedIn = false)
        phone.putFolder(FIRST_RANDOM_FOLDER_ID, "Work")
        phone.put(mark(1, "Old", FIRST_RANDOM_FOLDER_ID).copy(rawUrl = LINK, isFavorite = true))
        val card = sharer.share()
        sharer.connect()
        assertEquals(LoginPhase.Done, phone.signIn())
        assertOldIsInTheCloud()
        return phone to card
    }

    private fun assertOldIsInTheCloud() =
        assertEquals("Old", cloud.bookmarks.values.single { it["rawUrl"] == LINK }["title"])

    private fun Phone.assertHasOld() {
        signInAgain()
        val row = byLink(LINK)
        assertEquals("Old" to true, row.title to row.isFavorite)
        assertEquals("Work", allFolders().single { it.id == row.folderId }.name)
        assertOldIsInTheCloud()
    }

    /** Taps Undo on the card, and waits until all that it does is done. */
    private fun Phone.undoToTheEnd(card: ShareViewModel) {
        card.undo()
        awaitThat { cardWork.coroutineContext.job.children.none() }
        settle()
    }

    @Test
    fun a_delete_of_a_share_leaves_the_older_bookmark_that_took_its_document() {
        val other = phone()
        val (phone, _) = olderBookmarkInTheDocumentOf(other)

        other.deleteForGood(other.byLink(LINK).id)
        other.settle()

        phone.assertHasOld()
        other.assertHasOld()
    }

    @Test
    fun undo_of_a_share_leaves_the_older_bookmark_that_took_its_document() {
        val other = phone()
        val (phone, card) = olderBookmarkInTheDocumentOf(other)

        other.undoToTheEnd(card)

        phone.assertHasOld()
        other.assertHasOld()
    }

    @Test
    fun undo_of_a_share_leaves_the_older_bookmark_that_a_download_put_in_its_place() {
        val other = phone()
        val (phone, card) = olderBookmarkInTheDocumentOf(other)
        other.signInAgain()
        assertEquals("Old", other.byLink(LINK).title)

        other.undoToTheEnd(card)

        assertEquals("Old", other.byLink(LINK).title)
        phone.assertHasOld()
    }

    private fun newSave(id: Long) =
        Bookmark(id = id, rawUrl = LINK, title = "New", folderId = 1, asSaved = true)

    /** The other phone's save is older here, so its bookmark stays, with the save of this phone in it. */
    @Test
    fun a_delete_of_a_share_leaves_the_later_save_of_another_phone_that_went_into_it() {
        for (undo in listOf(false, true)) {
            putMark(9)
            val other = phone()
            val card = other.share()
            other.connect()
            val phone = phone(signedIn = false)
            awaitLaterTime()
            phone.put(newSave(2))
            // This one saves the link once more, later than the other phone.
            awaitLaterTime()
            runBlocking { other.bookmarks.saveIfFree(Bookmark(rawUrl = LINK), isNew = true) }
            other.connect()
            assertEquals(LoginPhase.Done, phone.signIn())
            assertEquals(2, cloud.bookmarks.size)

            if (undo) other.undoToTheEnd(card) else other.deleteForGood(other.byLink(LINK).id)
            other.settle()

            phone.signInAgain()
            assertEquals(1, phone.all().count { it.rawUrl == LINK })
            other.signInAgain()
            // Now it knows the link from the cloud, so a delete means the link.
            other.deleteForGood(other.byLink(LINK).id)
            other.settle()
            assertEquals(names(9), cloud.bookmarks.keys)
        }
    }

    @Test
    fun a_sign_out_also_sends_what_a_delete_that_was_not_carried_out_brought_back() {
        val other = phone()
        olderBookmarkInTheDocumentOf(other)
        // Its Undo is open until the sign-out, and the link is saved again meanwhile.
        runBlocking { other.bookmarks.delete(listOf(other.byLink(LINK).id)) }
        other.put(newSave(3))

        assertEquals(Done, other.signOut())

        assertTrue("Old" in cloud.bookmarks.values.map { it["title"] })
    }

    // An update from an earlier version

    /** A version 4 database: 1 with an edit that never got to the cloud, and 2 as the cloud has it. */
    private fun oldDatabase() {
        val old = runBlocking { helper.createDatabase(4) }
        old.execSQL("INSERT INTO bookmark_folder VALUES (1, 'home', NULL)")
        for ((id, title) in listOf(1L to "Edited", 2L to "Title 2")) {
            old.execSQL(
                "INSERT INTO bookmark (id, rawUrl, title, folderId, creation_date, synced, " +
                    "isRead, openCount, last_opened) " +
                    "VALUES ($id, '${link(id)}', '$title', 1, ${1_000 + id}, 1, 1, 3, 5000)"
            )
        }
        old.close()
        putMark(1, "openCount" to 1L, "lastOpened" to 9_000L)
        putMark(2)
    }

    @Test
    fun the_first_start_after_an_update_sends_the_opens_and_leaves_both_contents() {
        oldDatabase()
        val phone = phone(file = FILE)

        phone.connect()

        assertEquals("Edited", phone.bookmark(1).title)
        val sent = cloud.bookmarks.getValue("1")
        assertEquals("Title 1", sent["title"])
        assertEquals(
            listOf<Any?>(true, 3L, 9_000L),
            listOf("read", "openCount", "lastOpened").map { sent[it] }
        )
        assertEquals(9_000L, phone.bookmark(1).lastOpened)
        assertFalse(phone.bookmark(1).openWaits)
        // Later starts and opens change nothing about that.
        phone.connect()
        phone.open(phone.bookmark(1))
        phone.settle()
        assertEquals("Edited", phone.bookmark(1).title)
        assertEquals("Title 1", cloud.bookmarks.getValue("1")["title"])
        assertEquals(4L, cloud.bookmarks.getValue("1")["openCount"])
    }

    @Test
    fun after_an_update_a_sign_out_says_what_could_be_lost_and_replaces_nothing() {
        oldDatabase()
        val phone = phone(file = FILE)
        phone.connect()

        assertEquals(
            Question(Unsent(setOf(1), unprovenBookmarks = setOf(1))),
            phone.signOut()
        )
        phone.answer(lose = false)

        assertEquals("Edited", phone.bookmark(1).title)
        assertEquals("Title 1", cloud.bookmarks.getValue("1")["title"])
        assertEquals("uid-1", phone.bookmark(2).cloudOf)
        // An edit made now is the newest, on both sides.
        phone.edit(1) { it.copy(title = "Edited again") }
        phone.settle()
        assertEquals("Edited again", cloud.bookmarks.getValue("1")["title"])
        assertEquals(Done, phone.signOut())
    }

    @Test
    fun a_link_changed_in_an_earlier_version_does_not_come_back_or_take_the_row_away() {
        putMark(1)
        val phone = phone()
        phone.put(oldMark(1).copy(rawUrl = LINK, openWaits = true, openCount = 1, isRead = true))

        phone.connect()
        assertEquals(listOf(LINK), phone.all().map { it.rawUrl })
        assertTrue(phone.signOut() is Question)
        phone.answer(lose = false)

        assertEquals(listOf(LINK), phone.all().map { it.rawUrl })
        assertEquals(link(1), cloud.bookmarks.getValue("1")["rawUrl"])
    }

    @Test
    fun a_link_with_another_content_in_the_cloud_under_another_id_is_not_replaced_by_a_sign_out() {
        putMark(5, "rawUrl" to link(1), "title" to "Cloud")
        val phone = phone()
        phone.put(oldMark(1, title = "Phone"))

        assertEquals(Done, phone.signOut())

        assertEquals(
            setOf("Cloud", "Phone"),
            cloud.bookmarks.values.map { it["title"] }.toSet()
        )
    }

    @Test
    fun a_folder_that_gets_a_new_number_takes_its_bookmarks_along_and_replaces_no_content() {
        // Two phones of an earlier version each had a folder 2, and the later one is in the cloud.
        cloud.putFolder(2, "Recipes", 1)
        putMark(1, "folderId" to 2L)
        putMark(2, "folderId" to 2L, "title" to "Edited on the other phone")
        val phone = phone()
        phone.putFolder(2, "Work")
        phone.put(oldMark(1, folderId = 2), oldMark(2, folderId = 2), oldMark(3, folderId = 2))

        phone.connect()

        val work = phone.folderNamed("Work").id
        assertTrue(work != 2L)
        assertEquals(List(3) { work }, listOf(1L, 2L, 3L).map { phone.bookmark(it).folderId })
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
        assertEquals(work, cloud.bookmarks.getValue("3")["folderId"])
        assertEquals("Edited on the other phone", cloud.bookmarks.getValue("2")["title"])
        assertEquals("Title 2", phone.bookmark(2).title)
    }

    @Test
    fun a_preview_that_fills_in_a_bookmark_of_an_earlier_version_replaces_nothing_in_the_cloud() {
        cloud.putFolder(5, "Rust", 1)
        putMark(1, "title" to "Cloud", "folderId" to 5L, "favorite" to true)
        val phone = phone()
        phone.putFolder(5, "Rust")
        phone.put(oldMark(1).copy(title = null), oldMark(2).copy(title = null))

        runBlocking {
            for (id in listOf(1L, 2L)) {
                phone.bookmarks.fillIn(id) { it.copy(title = "From the page") }
            }
        }
        phone.connect()

        val sent = cloud.bookmarks.getValue("1")
        assertEquals(
            listOf("Cloud", 5L, true),
            listOf("title", "folderId", "favorite").map { sent[it] }
        )
        assertEquals("From the page", phone.bookmark(1).title)
        assertEquals("the cloud had none", "From the page", cloud.bookmarks["2"]?.get("title"))
        assertTrue(phone.signOut() is Question)
        phone.answer(lose = false)
        assertEquals("Cloud", cloud.bookmarks.getValue("1")["title"])
    }

    // An upload that was cut off

    /** Signs out while the upload of what [save] makes is on its way, up to the question. */
    private fun Phone.cutOff(id: Long, save: () -> Unit, delete: () -> Unit) {
        cloud.refused = names(99)
        save(mark(99))
        settle()
        retry = cloud.failsOnce("$id")
        save()
        awaitThat { "$id" in cloud.begun }
        delete()
        account.signOut()
        awaitThat { account.signOutState.value is Question }
    }

    private lateinit var retry: CountDownLatch

    @Test
    fun an_upload_that_failed_and_was_cut_off_does_not_put_a_deleted_bookmark_back() {
        val phone = phone()
        phone.cutOff(1, { phone.save(mark(1)) }, { phone.deleteForGood(1) })

        retry.countDown()
        phone.awaitThat { !cloud.busy }

        assertTrue(cloud.bookmarks.isEmpty())
        phone.answer(lose = false)
        phone.connect()
        assertTrue(cloud.bookmarks.isEmpty())
    }

    @Test
    fun a_folder_upload_that_failed_and_was_cut_off_does_not_put_a_deleted_folder_back() {
        val phone = phone()
        val save = {
            phone.putFolder(77, "Work")
            phone.bookmarks.sendToCloud()
        }
        phone.cutOff(77, save) {
            phone.deleteForGood(folderIds = listOf(77))
        }

        retry.countDown()
        phone.awaitThat { !cloud.busy }

        assertTrue(cloud.folders.isEmpty())
        phone.answer(lose = false)
    }

    @Test
    fun a_commit_on_its_way_at_the_sign_out_is_deleted_after_the_next_sign_in() {
        val phone = phone()
        phone.confirmsAtOnce()
        val slow = CountDownLatch(1).also { cloud.slow = it }
        phone.save(mark(1))
        phone.awaitThat { "1" in cloud.begun }
        phone.deleteForGood(1)
        phone.account.signOut()
        phone.awaitThat { phone.account.signOutState.value == Done }

        slow.countDown()
        phone.settle()
        assertEquals("it was on its way", names(1), cloud.bookmarks.keys)
        phone.signIn()
        phone.connect()

        assertTrue(phone.all().isEmpty())
        assertTrue(cloud.bookmarks.isEmpty())
        phone.connect()
        assertEquals(emptyList<Long>(), phone.waitingDeletes())
    }

    @Test
    fun a_folder_commit_on_its_way_at_the_sign_out_is_deleted_after_the_next_sign_in() {
        val phone = phone()
        phone.confirmsAtOnce()
        val slow = CountDownLatch(1).also { cloud.slow = it }
        val work = phone.folder("Work")
        phone.awaitThat { "$work" in cloud.begun }
        phone.deleteForGood(folderIds = listOf(work))
        phone.account.signOut()
        phone.awaitThat { phone.account.signOutState.value == Done }

        slow.countDown()
        phone.settle()
        assertEquals("it was on its way", names(work), cloud.folders.keys)
        phone.signIn()
        phone.connect()

        assertEquals(listOf(1L), phone.allFolders().map { it.id })
        assertTrue(cloud.folders.isEmpty())
    }

    @Test
    fun a_commit_that_arrives_after_the_app_was_closed_and_the_delete_was_sent_is_deleted_too() {
        val before = phone(file = FILE)
        val slow = CountDownLatch(1).also { cloud.slow = it }
        before.save(mark(1))
        before.awaitThat { "1" in cloud.begun }
        before.deleteForGood(1)
        before.awaitThat { before.waitingDeletes().isNotEmpty() }
        before.close()
        val after = phone(file = FILE)
        after.confirmsAtOnce()
        after.bookmarks.sendToCloud()
        after.awaitThat { after.sendingIsDone() }

        slow.countDown()
        after.settle()
        assertEquals("it was on its way", names(1), cloud.bookmarks.keys)
        after.connect()

        assertTrue(cloud.bookmarks.isEmpty())
    }

    @Test
    fun a_delete_that_found_nothing_is_confirmed_later_and_is_no_question_at_a_sign_out() {
        val phone = phone()
        cloud.offline = true
        phone.save(mark(1))
        phone.deleteForGood(1)
        phone.settle()
        phone.connect()
        assertEquals("sent, not confirmed yet", listOf(1L), phone.waitingDeletes())

        assertEquals(Done, phone.signOut())
        phone.signIn()
        assertEquals("too soon to confirm it", listOf(1L), phone.waitingDeletes())
        phone.confirmsAtOnce()
        phone.connect()

        assertEquals(emptyList<Long>(), phone.waitingDeletes())
    }

    // Refusals

    @Test
    fun a_refused_read_of_a_document_loses_nothing_and_it_is_sent_later() {
        val phone = phone()
        listOf(1L, 2L, 3L).forEach { phone.save(mark(it)) }
        phone.settle()
        cloud.refusedReads = names(1, 2)
        phone.edit(1) { it.copy(title = "Edited") }
        phone.edit(3) { it.copy(title = "Edited") }
        phone.deleteForGood(2)
        phone.settle()

        assertEquals(setOf(1L, 3L), phone.ids())
        assertEquals(names(1, 2, 3), cloud.bookmarks.keys)
        assertEquals("Edited", cloud.bookmarks.getValue("3")["title"])
        assertEquals(
            Question(Unsent(setOf(1), deletes = true)),
            phone.signOut()
        )
        phone.answer(lose = false)
        assertEquals("Edited", phone.bookmark(1).title)
        cloud.refusedReads = emptySet()
        phone.connect()

        assertEquals(names(1, 3), cloud.bookmarks.keys)
        assertEquals("Edited", cloud.bookmarks.getValue("1")["title"])
    }

    @Test
    fun a_refused_list_loses_nothing_at_a_sign_in_or_a_sign_out() {
        val phone = phone()
        phone.save(mark(1))
        phone.settle()
        phone.put(oldMark(2))
        cloud.unreadableCode = Code.PERMISSION_DENIED
        for (collection in listOf("Folders", "Bookmarks")) {
            cloud.unreadable = collection
            assertEquals(
                Question(Unsent(setOf(2), unprovenBookmarks = setOf(2))),
                phone.signOut()
            )
            phone.answer(lose = false)
            phone.accounts.signOut()
            assertEquals(LoginPhase.Failed, phone.signIn())
            assertEquals(setOf(1L, 2L), phone.ids())
            phone.accounts.signedIn.value = true
        }
        assertEquals(names(1), cloud.bookmarks.keys)
        cloud.unreadable = null
        phone.accounts.signOut()

        assertEquals(LoginPhase.Done, phone.signIn())
        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
    }

    @Test
    fun a_refused_link_query_keeps_the_delete_stored_and_the_other_bookmarks() {
        putMark(1)
        putMark(2)
        val phone = phone(signedIn = false)
        phone.signIn()
        cloud.refusesLinkQueries = true
        phone.deleteForGood(1)
        phone.settle()

        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(listOf(1L), phone.waitingDeletes())
        phone.signInAgain()
        assertEquals("it does not come back here", setOf(2L), phone.ids())
        cloud.refusesLinkQueries = false
        phone.connect()

        assertEquals(names(2), cloud.bookmarks.keys)
        assertEquals(emptyList<Long>(), phone.waitingDeletes())
    }

    // A folder that another phone deleted while this one saved something into it

    /** This phone saves 1 into Work without a connection, and another one deletes Work. */
    private fun savedIntoDeletedFolder(id: Long): Phone {
        cloud.putFolder(id, "Work", 1)
        putMark(9)
        val phone = phone(signedIn = false)
        phone.signIn()
        val other = phone(signedIn = false)
        other.signIn()
        cloud.offline = true
        phone.save(mark(1, folderId = id))
        phone.settle()
        cloud.offline = false
        other.deleteForGood(folderIds = listOf(id))
        other.settle()
        assertTrue(cloud.folders.isEmpty())
        return phone
    }

    @Test
    fun a_bookmark_saved_into_a_folder_that_is_gone_from_the_cloud_brings_the_folder_back() {
        for (id in listOf(3L, FIRST_RANDOM_FOLDER_ID)) {
            val phone = savedIntoDeletedFolder(id)

            phone.connect()

            assertEquals(id, cloud.bookmarks.getValue("1")["folderId"])
            assertEquals("Work", cloud.folders.getValue("$id")["name"])
            cloud.remove("Folders", id)
        }
    }

    @Test
    fun a_bookmark_does_not_land_in_another_folder_that_got_the_number_of_its_deleted_one() {
        val phone = savedIntoDeletedFolder(3)
        cloud.putFolder(3, "Recipes", 1)

        phone.connect()

        val work = phone.folderNamed("Work").id
        assertTrue(work != 3L)
        assertEquals(work, phone.bookmark(1).folderId)
        assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
        assertEquals("Work", cloud.folders.getValue("$work")["name"])
        assertEquals("Recipes", cloud.folders.getValue("3")["name"])
    }

    @Test
    fun a_connection_that_drops_before_the_check_of_a_folder_only_delays_it() {
        val phone = savedIntoDeletedFolder(3)
        cloud.writesUntilDrop = 1
        phone.started()
        assertEquals(3L, cloud.bookmarks.getValue("1")["folderId"])
        assertTrue(cloud.folders.isEmpty())
        assertTrue("the bookmark counts as sent", phone.bookmark(1).synced)

        cloud.writesUntilDrop = Int.MAX_VALUE
        phone.connect()

        assertEquals("Work", cloud.folders.getValue("3")["name"])
        // It is checked once: what another phone does with it later is its own.
        cloud.remove("Folders", 3)
        phone.connect()
        assertTrue(cloud.folders.isEmpty())
    }

    @Test
    fun a_folder_is_checked_too_when_the_answer_to_its_bookmark_was_lost() {
        val phone = savedIntoDeletedFolder(3)
        cloud.losesAnswer = true
        phone.started()
        assertEquals(3L, cloud.bookmarks.getValue("1")["folderId"])
        assertFalse(phone.bookmark(1).synced)

        phone.connect()

        assertEquals("Work", cloud.folders.getValue("3")["name"])
    }

    @Test
    fun a_folder_that_got_empty_before_its_check_stays_gone() {
        val phone = savedIntoDeletedFolder(3)
        cloud.writesUntilDrop = 1
        phone.started()
        cloud.writesUntilDrop = Int.MAX_VALUE
        phone.edit(1) { it.copy(folderId = 1) }

        phone.connect()

        assertEquals(1L, cloud.bookmarks.getValue("1")["folderId"])
        assertTrue(cloud.folders.isEmpty())
    }

    /** As [savedIntoDeletedFolder], and the connection drops after the bookmark, before the check. */
    private fun checkIsKept(): Phone {
        val phone = savedIntoDeletedFolder(3)
        cloud.writesUntilDrop = 1
        phone.started()
        assertEquals(3L, cloud.bookmarks.getValue("1")["folderId"])
        assertTrue(cloud.folders.isEmpty())
        cloud.writesUntilDrop = Int.MAX_VALUE
        cloud.offline = false
        cloud.queries.clear()
        return phone
    }

    /** Another phone signs in and deletes bookmark 1 and [folderIds], as a person does. */
    private fun anotherDeletes(vararg folderIds: Long) {
        val other = phone(signedIn = false)
        assertEquals(LoginPhase.Done, other.signIn())
        other.deleteForGood(1, folderIds = folderIds.toList())
        other.settle()
        assertFalse("1" in cloud.bookmarks)
        assertTrue(folderIds.none { "$it" in cloud.folders })
        cloud.queries.clear()
    }

    private fun folderQueries() = cloud.queries.filter { it.first == "folderId" }

    @Test
    fun a_folder_deleted_with_its_bookmark_before_a_kept_check_stays_gone() {
        val phone = checkIsKept()
        anotherDeletes()

        phone.connect()

        assertTrue(cloud.folders.isEmpty())
        assertEquals("one document at most", listOf("folderId" to 1L), folderQueries())
        // The check is done, so nothing more is asked for.
        phone.connect()
        assertEquals(1, folderQueries().size)
        phone.signInAgain()
        assertEquals(setOf(9L), phone.ids())
        assertEquals(listOf("home"), phone.allFolders().map { it.name })
        assertTrue(cloud.folders.isEmpty())
    }

    @Test
    fun a_folder_with_a_new_number_stays_gone_when_another_phone_deletes_it_later() {
        val phone = savedIntoDeletedFolder(3)
        cloud.putFolder(3, "Recipes", 1)
        phone.connect()
        val work = phone.folderNamed("Work").id
        assertEquals("Work", cloud.folders.getValue("$work")["name"])
        assertTrue("nothing was kept, so nothing is asked", folderQueries().isEmpty())
        anotherDeletes(work)

        phone.connect()

        assertEquals(names(3), cloud.folders.keys)
        phone.signInAgain()
        assertEquals(setOf(9L), phone.ids())
        assertEquals(setOf("home", "Recipes"), phone.allFolders().map { it.name }.toSet())
        assertEquals(names(3), cloud.folders.keys)
    }

    @Test
    fun a_kept_check_brings_the_folder_back_for_the_bookmark_of_another_phone() {
        val phone = checkIsKept()
        anotherDeletes()
        putMark(8, "folderId" to 3L)

        phone.connect()

        assertEquals("Work", cloud.folders.getValue("3")["name"])
        assertFalse("1" in cloud.bookmarks)
    }

    @Test
    fun a_kept_check_of_a_folder_that_the_cloud_has_asks_for_no_bookmark() {
        val phone = checkIsKept()
        cloud.putFolder(3, "Work", 1)

        phone.connect()

        assertTrue(folderQueries().isEmpty())
        assertEquals(names(3), cloud.folders.keys)
    }

    @Test
    fun a_kept_check_that_finds_another_folder_moves_only_a_bookmark_that_the_cloud_still_has() {
        for (deleted in listOf(true, false)) {
            val phone = checkIsKept()
            if (deleted) anotherDeletes()
            cloud.putFolder(3, "Recipes", 1)
            putMark(8, "folderId" to 3L)

            phone.connect()

            assertEquals(3L, cloud.bookmarks.getValue("8")["folderId"])
            if (deleted) {
                assertEquals(names(3), cloud.folders.keys)
                assertEquals(names(8, 9), cloud.bookmarks.keys)
            } else {
                val work = phone.folderNamed("Work").id
                assertEquals(names(3, work), cloud.folders.keys)
                assertEquals(work, cloud.bookmarks.getValue("1")["folderId"])
            }
            cloud.folders.keys.forEach { cloud.remove("Folders", it.toLong()) }
            cloud.bookmarks.keys.forEach { cloud.remove("Bookmarks", it.toLong()) }
        }
    }

    @Test
    fun a_check_that_waits_is_not_made_in_another_account() {
        val phone = savedIntoDeletedFolder(3)
        cloud.writesUntilDrop = 1
        phone.started()
        cloud.writesUntilDrop = Int.MAX_VALUE
        // The session ran out by itself, so nobody signed out.
        phone.accounts.signOut()
        cloud.offline = false
        cloud.putOtherFolder(3, "Work", 1)
        cloud.putOtherBookmark(
            5,
            "id" to 5L,
            "rawUrl" to link(5),
            "folderId" to 3L,
            "creationDate" to 1_005L
        )
        phone.accounts.uid = FakeCloud.OTHER_ACCOUNT
        // Or a check right after the sign-in would find the folder and be done.
        cloud.refusedReads = names(3)
        assertEquals(LoginPhase.Done, phone.signIn())
        cloud.refusedReads = emptySet()
        assertEquals(3L, phone.bookmark(5).folderId)
        cloud.remove("${FakeCloud.OTHER_ACCOUNT}/Folders", 3)

        phone.connect()

        assertTrue(cloud.otherFolders.isEmpty())
    }

    @Test
    fun an_edit_that_loses_does_not_bring_a_deleted_folder_back() {
        cloud.putFolder(3, "Work", 1)
        putMark(1, "folderId" to 3L)
        val phone = phone(signedIn = false)
        phone.signIn()
        val other = phone(signedIn = false)
        other.signIn()
        cloud.offline = true
        phone.edit(1) { it.copy(title = "Edited") }
        phone.settle()
        awaitLaterTime()
        cloud.offline = false
        other.deleteForGood(folderIds = listOf(3))
        other.settle()

        phone.connect()

        assertTrue(cloud.folders.isEmpty())
        assertEquals(1L, cloud.bookmarks.getValue("1")["folderId"])
    }

    // Folders of earlier versions

    @Test
    fun a_folder_with_an_old_number_deleted_without_an_account_leaves_the_one_of_another_phone() {
        cloud.putFolder(2, "Work", 1)
        putMark(1, "folderId" to 2L)
        val phone = phone(signedIn = false)
        phone.putFolder(2, "Work")
        phone.deleteForGood(folderIds = listOf(2))
        phone.settle()

        phone.signIn()

        assertEquals(names(2), cloud.folders.keys)
        assertEquals("Work", phone.allFolders().single { it.id == 2L }.name)
        assertEquals(2L, phone.bookmark(1).folderId)
    }

    @Test
    fun a_new_folder_deleted_without_an_account_is_not_in_the_cloud_later() {
        val phone = phone(signedIn = false)
        val work = phone.folder("Work")
        phone.deleteForGood(folderIds = listOf(work))
        phone.settle()
        assertEquals(listOf(work), phone.waitingDeletes())

        phone.signIn()

        assertTrue(cloud.folders.isEmpty())
        assertNull(phone.allFolders().firstOrNull { it.id == work })
    }

    private companion object {
        const val FILE = "cloud-loss-test.db"
        const val LINK = "https://shared.example/"
        const val THEIRS = 50L
    }
}

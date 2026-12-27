package xyz.graphitenerd.tassel

import android.content.Context
import android.database.SQLException
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.screens.create.SaveError
import xyz.graphitenerd.tassel.screens.share.LinkPreview
import xyz.graphitenerd.tassel.screens.share.PreviewPhase
import xyz.graphitenerd.tassel.screens.share.SharePhase
import xyz.graphitenerd.tassel.screens.share.ShareViewModel

/**
 * A link that the account has as "Theirs", in Rust and as a favourite, is saved again on a phone that
 * does not know it. The bookmark that was there first stays at the next sign-in.
 */
@RunWith(AndroidJUnit4::class)
class SavedAgainTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cloud = FakeCloud()
    private val phones = mutableListOf<Phone>()

    @Before
    fun fill() {
        context.deleteDatabase(FILE)
        cloud.putFolder(RUST, "Rust", 1)
        cloud.putBookmark(
            THEIRS,
            "id" to THEIRS,
            "rawUrl" to LINK,
            "title" to "Theirs",
            "desc" to "Their text",
            "folderId" to RUST,
            "favorite" to true,
            "creationDate" to 1_000L,
            "changedAt" to 2_000L
        )
    }

    @After
    fun close() {
        phones.forEach { it.close() }
        context.deleteDatabase(FILE)
    }

    private fun phone(signedIn: Boolean = false, file: String? = null, driver: CountingDriver? = null) =
        (if (driver == null) Phone(cloud, signedIn, file) else Phone(cloud, signedIn, file, driver))
            .also { phones += it }

    /** Where the share cards do their work, as it goes on when a card is closed. */
    private val cardWork = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun Phone.card() = ShareViewModel(
        bookmarks,
        folders,
        { LinkPreview(it, "From the page", "Page text", null, null, "Site", null) },
        Dispatchers.IO,
        cardWork,
        SavedStateHandle()
    )

    /** Shares the link; the card fills in its preview. */
    private fun Phone.share(): ShareViewModel = card().also { card ->
        card.start(LINK, null)
        awaitThat {
            card.state.value.phase == SharePhase.Saved &&
                card.state.value.preview == PreviewPhase.Ready
        }
    }

    private fun Phone.pick(card: ShareViewModel, folder: String) {
        val id = folderNamed(folder).id
        card.changeFolder()
        awaitThat { card.folderSheet.state.value.visible }
        card.folderSheet.pick(id)
        awaitThat { card.folderSheet.confirmTarget()?.id == id }
        card.confirmFolder()
        awaitThat { byLink(LINK).folderId == id }
    }

    /** Saves the link with the form of Add, and waits for its answer. */
    private fun Phone.saveInForm(title: String): NewBookmarkViewModel {
        val form = NewBookmarkViewModel(
            bookmarks,
            folders,
            Dispatchers.IO,
            SavedStateHandle(),
            TasselRoute.AddBookmark(1)
        )
        form.addressField.setTextAndPlaceCursorAtEnd(LINK)
        form.titleField.setTextAndPlaceCursorAtEnd(title)
        awaitThat { form.form.value.canSave }
        form.saveBookmarkForm()
        awaitThat { form.uiState.value.let { it.bookmarkSaved || it.saveError != null } }
        form.viewModelScope.cancel()
        settle()
        return form
    }

    private fun Phone.signInAgain() {
        accounts.signOut()
        signIn()
    }

    /** The one bookmark of the link is Theirs, whole and in [folder], here and in the cloud. */
    private fun Phone.assertTheirs(folder: Long = RUST) {
        val here = byLink(LINK)
        assertEquals(listOf("Theirs", "Their text", true), listOf(here.title, here.desc, here.isFavorite))
        assertEquals(folder, here.folderId)
        val there = cloud.bookmarks.getValue("${here.id}")
        assertEquals(
            listOf("Theirs", "Their text", true, folder),
            listOf("title", "desc", "favorite", "folderId").map { there[it] }
        )
        assertTrue(here.synced)
    }

    @Test
    fun the_first_bookmark_stays_when_its_link_is_shared_again() {
        val phone = phone()
        phone.share().close()

        phone.signIn()

        phone.assertTheirs()
        assertEquals(setOf("$THEIRS"), cloud.bookmarks.keys)
    }

    @Test
    fun the_first_bookmark_stays_when_its_link_is_added_again_in_the_form() {
        val phone = phone()
        phone.saveInForm("Typed")

        phone.signIn()

        phone.assertTheirs()
    }

    @Test
    fun the_first_bookmark_goes_to_the_folder_that_was_picked_on_the_share_card() {
        val phone = phone()
        phone.folder("Picked")
        val card = phone.share()
        phone.pick(card, "Picked")
        card.close()

        phone.signIn()

        phone.assertTheirs(phone.folderNamed("Picked").id)
        assertEquals(setOf("$THEIRS"), cloud.bookmarks.keys)
    }

    /** A card that is still open when a sign-in puts Theirs in the place of its save. */
    private fun Phone.shareThenSignIn(): ShareViewModel = share().also {
        signInAgain()
        assertEquals("Theirs", byLink(LINK).title)
    }

    @Test
    fun a_folder_picked_after_the_first_bookmark_took_the_place_of_the_save_moves_that_one() {
        for (sentFirst in listOf(false, true)) {
            fill()
            val phone = phone(signedIn = sentFirst)
            phone.folder("Picked $sentFirst")
            val card = phone.shareThenSignIn()

            phone.pick(card, "Picked $sentFirst")
            card.close()
            phone.settle()

            assertEquals("Picked $sentFirst", card.state.value.folderLabel)
            phone.assertTheirs(phone.folderNamed("Picked $sentFirst").id)
        }
    }

    @Test
    fun undo_on_that_card_leaves_the_first_bookmark_in_its_own_folder() {
        for (picks in listOf(false, true)) {
            fill()
            val phone = phone()
            phone.folder("Picked $picks")
            val card = phone.shareThenSignIn()
            if (picks) phone.pick(card, "Picked $picks")

            card.undo()
            phone.awaitThat { cardWork.coroutineContext.job.children.none() }
            phone.settle()

            phone.assertTheirs()
            assertEquals(setOf("$THEIRS"), cloud.bookmarks.keys)
        }
    }

    @Test
    fun a_folder_picked_before_the_first_bookmark_changed_does_not_move_it() {
        val phone = phone()
        phone.folder("Picked")
        val card = phone.share()
        phone.pick(card, "Picked")
        card.close()
        val other = phone()
        other.signIn()
        Thread.sleep(2) // a later change has a later time
        other.bookmarks.updateFavoriteStatus(LINK, false)
        other.settle()
        other.bookmarks.updateFavoriteStatus(LINK, true)
        other.settle()

        phone.signIn()

        phone.assertTheirs()
    }

    @Test
    fun a_new_save_that_was_edited_wins_as_a_whole() {
        val edits = listOf<(Phone) -> Unit>(
            { phone -> phone.edit(phone.byLink(LINK).id) { it.copy(title = "Mine") } },
            { phone -> phone.bookmarks.updateFavoriteStatus(LINK, true) }
        )
        val titles = edits.map { edit ->
            val phone = phone()
            phone.share().close()
            edit(phone)
            phone.settle()
            phone.signIn()
            assertEquals(1L, phone.all().single().folderId)
            assertEquals("Page text", phone.all().single().desc)
            phone.all().single().title
        }
        assertEquals(listOf("Mine", "From the page"), titles)
    }

    @Test
    fun a_preview_that_fills_in_a_known_bookmark_does_not_beat_an_edit() {
        cloud.putBookmark(
            THEIRS,
            "id" to THEIRS,
            "rawUrl" to LINK,
            "folderId" to 1L,
            "creationDate" to 1_000L,
            "changedAt" to 2_000L
        )
        val phone = phone()
        phone.signIn()
        val other = phone()
        other.signIn()
        other.edit(THEIRS) { it.copy(title = "Edited") }
        other.settle()

        phone.share().close()
        phone.settle()

        phone.signInAgain()
        assertEquals("Edited", phone.all().single().title)
        assertEquals("Edited", cloud.bookmarks.getValue("$THEIRS")["title"])
    }

    @Test
    fun three_phones_that_shared_the_link_all_end_with_the_first_bookmark() {
        // The first two are signed in and send theirs at once, before they have seen the cloud copy.
        val all = listOf(phone(signedIn = true), phone(signedIn = true), phone())
        all.forEach {
            it.share().close()
            it.settle()
        }
        assertEquals(3, cloud.bookmarks.size)

        all.forEach { it.signInAgain() }
        all.reversed().forEach { it.signInAgain() }

        all.forEach { it.assertTheirs() }
    }

    @Test
    fun of_three_new_saves_the_first_stays_and_the_last_picked_folder_holds() {
        cloud.remove("Bookmarks", THEIRS)
        val all = listOf(phone(), phone(), phone())
        val first = all.map { phone ->
            phone.share().close()
            Thread.sleep(2)
            phone.byLink(LINK)
        }.first()
        all[2].folder("Picked")
        val card = all[2].share()
        all[2].pick(card, "Picked")
        card.close()

        all.reversed().forEach { it.signIn() }
        all.forEach { it.signInAgain() }

        val picked = all[2].folderNamed("Picked").id
        all.forEach {
            assertEquals(first.creationDate, it.all().single().creationDate)
            assertEquals(picked, it.all().single().folderId)
        }
    }

    // A save after another phone deleted the link

    /**
     * Another phone deletes Theirs without a connection; the cloud does not hear of it yet. It holds
     * one more bookmark, as a phone removes nothing when it finds the cloud empty.
     */
    private fun phoneWithWaitingDelete(): Phone = phone().also { other ->
        cloud.putBookmark(9, "id" to 9L, "rawUrl" to "https://nine.invalid/", "creationDate" to 9L)
        other.signIn()
        cloud.offline = true
        other.deleteForGood(THEIRS)
        other.settle()
        cloud.offline = false
        Thread.sleep(2) // a later save has a later time
    }

    @Test
    fun a_save_survives_an_older_delete_of_a_phone_that_connects_later() {
        val other = phoneWithWaitingDelete()
        val phone = phone()
        phone.share().close()
        phone.signIn()

        other.connect()

        assertEquals(setOf("$THEIRS", "9"), cloud.bookmarks.keys)
        phone.signInAgain()
        phone.assertTheirs()
        other.signInAgain()
        other.assertTheirs()
    }

    @Test
    fun a_save_survives_an_older_delete_that_arrives_before_its_upload() {
        val other = phoneWithWaitingDelete()
        val phone = phone()
        phone.share().close()
        cloud.writesUntilDrop = 0
        phone.signIn()
        cloud.writesUntilDrop = Int.MAX_VALUE

        other.connect()
        assertEquals(setOf("9"), cloud.bookmarks.keys)
        phone.connect()

        phone.signInAgain()
        phone.assertTheirs()
    }

    @Test
    fun a_known_link_that_is_saved_again_survives_an_older_delete_too() {
        val saves = listOf<(Phone) -> Unit>(
            { it.share().close() },
            { phone -> assertNotNull(phone.saveInForm("Typed").uiState.value.saveError) }
        )
        for (save in saves) {
            fill()
            val phone = phone()
            phone.signIn()
            val other = phoneWithWaitingDelete()
            save(phone)
            phone.settle()

            other.connect()

            phone.signInAgain()
            phone.assertTheirs()
        }
    }

    @Test
    fun a_delete_after_the_link_was_saved_again_still_deletes_it() {
        val other = phone()
        other.signIn()
        val phone = phone()
        phone.share().close()
        phone.signIn()
        phone.assertTheirs()
        Thread.sleep(2)

        other.deleteForGood(THEIRS)
        other.settle()

        assertTrue(cloud.bookmarks.isEmpty())
        phone.share().close()
        phone.settle()
        assertEquals("saved once more", 1, cloud.bookmarks.size)
        phone.deleteForGood(phone.byLink(LINK).id)
        phone.settle()
        listOf(phone, other).forEach {
            it.signInAgain()
            assertTrue(it.all().isEmpty())
        }
        assertTrue(cloud.bookmarks.isEmpty())
    }

    // An edit form that was opened before the first bookmark came

    /** Opens the form of the bookmark that the phone has, and saves it after [meanwhile]. */
    private fun Phone.editInForm(change: (NewBookmarkViewModel) -> Unit, meanwhile: () -> Unit) {
        val form = NewBookmarkViewModel(
            bookmarks,
            folders,
            Dispatchers.IO,
            SavedStateHandle(),
            TasselRoute.EditBookmark(byLink(LINK).id)
        )
        awaitThat { form.form.value.isEdit && !form.form.value.loading }
        meanwhile()
        change(form)
        form.saveBookmarkForm()
        awaitThat { form.uiState.value.bookmarkSaved }
        form.viewModelScope.cancel()
        settle()
    }

    @Test
    fun an_edit_form_changes_only_its_title_in_the_first_bookmark_that_came_meanwhile() {
        val phone = phone()
        phone.share().close()

        phone.editInForm({ it.titleField.setTextAndPlaceCursorAtEnd("Mine") }) { phone.signIn() }

        val here = phone.all().single()
        assertEquals(THEIRS, here.id)
        val there = cloud.bookmarks.getValue("$THEIRS")
        val whole = listOf("Mine", "Their text", true, RUST)
        assertEquals(whole, listOf(here.title, here.desc, here.isFavorite, here.folderId))
        assertEquals(whole, listOf("title", "desc", "favorite", "folderId").map { there[it] })
    }

    @Test
    fun an_edit_form_without_a_change_leaves_the_first_bookmark_that_came_meanwhile() {
        val phone = phone()
        phone.share().close()

        phone.editInForm({}) { phone.signIn() }

        phone.assertTheirs()
        assertEquals(2_000L, phone.all().single().changedAt)
    }

    // A save at the same moment as a download

    /** Whether the save held the database, so that no download could write, when it had looked. */
    private var saveHeldTheDatabase: Boolean? = null

    /**
     * Right after its look number [look] with [search], [phone] gets a whole download. It runs to its
     * end there, unless the save holds the database: then it begins there and has to wait.
     */
    private fun CountingDriver.downloadAfterLook(look: Int, search: String, phone: Phone) {
        val download = {
            saveHeldTheDatabase = isDatabaseHeld()
            val job = CoroutineScope(Dispatchers.IO).launch {
                phone.bookmarks.loadFromCloud({ true }) {
                    phone.accounts.signInWithGoogleIdToken("t")
                }
            }
            download = job
            if (saveHeldTheDatabase == false) runBlocking { job.join() }
        }
        afterRead = search to if (look == 1) download else ({ afterRead = search to download })
    }

    private var download: Job? = null

    /** A second connection cannot begin to write while a transaction that writes is open. */
    private fun isDatabaseHeld(): Boolean {
        val second = AndroidSQLiteDriver().open(context.getDatabasePath(FILE).path)
        return try {
            second.execSQL("PRAGMA busy_timeout = 0")
            second.execSQL("BEGIN IMMEDIATE")
            second.execSQL("ROLLBACK")
            false
        } catch (e: SQLException) {
            assertTrue("$e", "locked" in e.message.orEmpty() || "busy" in e.message.orEmpty())
            true
        } finally {
            second.close()
        }
    }

    private fun phoneWithDownloadDuringSave(look: Int): Phone {
        val driver = CountingDriver()
        return phone(file = FILE, driver = driver).also {
            driver.downloadAfterLook(look, "SELECT * FROM bookmark WHERE rawUrl", it)
        }
    }

    /** The look and the save were one step, and the download came after it. */
    private fun Phone.assertTheirsAfterTheDownload() {
        awaitThat { download?.isCompleted == true }
        settle()
        assertEquals(true, saveHeldTheDatabase)
        assertTheirs()
        assertEquals(THEIRS, all().single().id)
    }

    @Test
    fun a_share_during_a_download_of_its_link_does_not_replace_the_bookmark() {
        val phone = phoneWithDownloadDuringSave(look = 1)

        phone.share().close()

        phone.assertTheirsAfterTheDownload()
    }

    /** The form looks before it fetches the page, and once more when it saves. */
    @Test
    fun a_form_saved_during_a_download_of_its_link_does_not_replace_the_bookmark() {
        val phone = phoneWithDownloadDuringSave(look = 2)

        phone.saveInForm("Typed")

        phone.assertTheirsAfterTheDownload()
    }

    /** The download has a newer version of the bookmark; the edit is later, so its title stays. */
    @Test
    fun no_download_comes_between_the_look_and_the_save_of_an_edit() {
        val driver = CountingDriver()
        val phone = phone(file = FILE, driver = driver)
        phone.signIn()
        phone.accounts.signOut()
        val other = phone()
        other.signIn()
        other.edit(THEIRS) { it.copy(desc = "Newer text") }
        other.settle()

        phone.editInForm({ it.titleField.setTextAndPlaceCursorAtEnd("Mine") }) {
            driver.downloadAfterLook(1, "SELECT * FROM bookmark WHERE id IN", phone)
        }

        phone.awaitThat { download?.isCompleted == true }
        phone.settle()
        assertEquals(true, saveHeldTheDatabase)
        assertEquals("Mine", phone.byLink(LINK).title)
    }

    @Test
    fun a_form_says_so_when_the_link_came_since() {
        val phone = phone()
        phone.signIn()

        val form = phone.saveInForm("Typed")

        assertNotNull(form.uiState.value.saveError as? SaveError.LinkTaken)
        phone.assertTheirs()
    }

    private companion object {
        const val FILE = "saved-again"

        // A host that never resolves: no test here reaches a page.
        const val LINK = "https://saved.invalid/"
        const val THEIRS = 77L
        const val RUST = 5L
    }
}

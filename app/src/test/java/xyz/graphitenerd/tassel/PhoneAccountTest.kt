package xyz.graphitenerd.tassel

import android.content.Context
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.screens.SignOutUiState.Done
import xyz.graphitenerd.tassel.screens.SignOutUiState.Question
import xyz.graphitenerd.tassel.screens.login.LoginPhase

/**
 * The phone knows whose bookmarks it holds, also when nothing was confirmed in a cloud: another
 * account never gets them without a question. The first account is "uid-1".
 */
@RunWith(AndroidJUnit4::class)
class PhoneAccountTest {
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
        phones.forEach { it.close() }
        context.deleteDatabase(FILE)
    }

    private fun phone(
        signedIn: Boolean = false,
        file: String? = FILE,
        driver: SQLiteDriver = AndroidSQLiteDriver()
    ) = Phone(cloud, signedIn, file, driver).also { phones += it }

    /** The database of version 4, with bookmarks 1 and 2 marked as sent and 2 in the folder Work. */
    private fun oldDatabase() {
        val old = runBlocking { helper.createDatabase(4) }
        old.execSQL("INSERT INTO bookmark_folder VALUES (1, 'home', NULL), ($WORK, 'Work', 1)")
        for ((id, folder) in listOf(1L to 1L, 2L to WORK)) {
            old.execSQL(
                "INSERT INTO bookmark (id, rawUrl, folderId, creation_date, synced) " +
                    "VALUES ($id, '${link(id)}', $folder, ${1_000 + id}, 1)"
            )
        }
        old.close()
    }

    /** An old database whose signed-in app started once without a connection. */
    private fun updated(): Phone {
        oldDatabase()
        cloud.offline = true
        val phone = phone(signedIn = true)
        phone.started()
        cloud.offline = false
        return phone
    }

    private fun link(id: Long) = "https://site.example/$id"

    private fun mark(id: Long) =
        Bookmark(id = id, rawUrl = link(id), folderId = 1, creationDate = 1_000 + id)

    private fun fields(id: Long) = arrayOf(
        "id" to id,
        "rawUrl" to link(id),
        "folderId" to 1L,
        "creationDate" to 1_000 + id
    )

    private fun names(vararg ids: Long) = ids.map { "$it" }.toSet()

    private fun Phone.ids() = all().map { it.id }.toSet()

    private fun Phone.signsInAs(uid: String): LoginPhase {
        accounts.uid = uid
        beginSignIn()
        awaitThat {
            account.login.value.phase != LoginPhase.SigningIn ||
                account.signOutState.value is Question
        }
        if (account.signOutState.value !is Question) settle()
        return account.login.value.phase
    }

    // An old database of a signed-in person

    @Test
    fun after_the_update_another_account_is_asked_and_cancel_keeps_all_for_the_first() {
        val phone = updated()
        phone.accounts.signOut()

        phone.signsInAs(OTHER)
        assertEquals(
            Question(
                Unsent(
                    bookmarks = setOf(1, 2),
                    folders = setOf(WORK),
                    unprovenBookmarks = setOf(1, 2),
                    unprovenFolders = setOf(WORK)
                ),
                otherAccount = true
            ),
            phone.account.signOutState.value
        )
        assertEquals(LoginPhase.Ready, phone.answerSignIn(lose = false))

        assertFalse(phone.accounts.hasUser())
        assertEquals(setOf(1L, 2L), phone.ids())
        assertTrue(cloud.otherBookmarks.isEmpty() && cloud.otherFolders.isEmpty())
        assertEquals(LoginPhase.Done, phone.signsInAs(FIRST))
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(names(WORK), cloud.folders.keys)
    }

    @Test
    fun after_the_update_another_account_that_goes_on_gets_nothing_of_the_first() {
        val phone = updated()
        phone.accounts.signOut()
        cloud.putOtherBookmark(7, *fields(7))

        phone.signsInAs(OTHER)
        assertEquals(LoginPhase.Done, phone.answerSignIn(lose = true))

        assertEquals(setOf(7L), phone.ids())
        assertEquals(names(7), cloud.otherBookmarks.keys)
        assertTrue(cloud.otherFolders.isEmpty())
        phone.accounts.signOut()
        assertEquals("the phone is the other account's now", LoginPhase.Done, phone.signsInAs(OTHER))
    }

    @Test
    fun after_the_update_the_same_account_gets_no_question() {
        val phone = updated()
        phone.accounts.signOut()

        assertEquals(LoginPhase.Done, phone.signsInAs(FIRST))

        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.bookmarks.keys)
        assertEquals(names(WORK), cloud.folders.keys)
    }

    @Test
    fun an_old_phone_where_nobody_signed_in_goes_to_the_account_that_signs_in() {
        oldDatabase()
        val phone = phone()
        phone.started()

        assertEquals(LoginPhase.Done, phone.signsInAs(OTHER))

        assertEquals(setOf(1L, 2L), phone.ids())
        assertEquals(names(1, 2), cloud.otherBookmarks.keys)
        assertEquals(names(WORK), cloud.otherFolders.keys)
    }

    @Test
    fun a_start_signed_in_is_remembered_by_the_next_start_signed_out() {
        updated().close()
        val phone = phone()
        phone.started()

        phone.signsInAs(OTHER)

        assertTrue(phone.account.signOutState.value is Question)
        phone.answerSignIn(lose = false)
        assertTrue(cloud.otherBookmarks.isEmpty())
    }

    // What belongs to whom later

    @Test
    fun a_sign_in_is_remembered_also_when_nothing_was_sent_after_it() {
        val phone = phone()
        phone.signsInAs(FIRST)
        cloud.offline = true
        phone.save(mark(1))
        phone.settle()
        phone.accounts.signOut()
        cloud.offline = false

        phone.signsInAs(OTHER)

        assertEquals(Question(Unsent(setOf(1)), otherAccount = true), phone.account.signOutState.value)
        phone.answerSignIn(lose = false)
        assertTrue(cloud.otherBookmarks.isEmpty())
    }

    @Test
    fun after_a_sign_out_what_is_saved_signed_out_goes_to_the_next_account() {
        val phone = phone(signedIn = true)
        phone.save(mark(1))
        phone.settle()
        assertEquals(Done, phone.signOut())
        phone.save(mark(2))

        assertEquals(LoginPhase.Done, phone.signsInAs(OTHER))

        assertEquals(setOf(2L), phone.ids())
        assertEquals(names(2), cloud.otherBookmarks.keys)
        assertEquals(names(1), cloud.bookmarks.keys)
    }

    @Test
    fun a_delete_made_after_the_session_ended_waits_for_the_first_account() {
        val phone = updated()
        listOf(1L, 2L).forEach { cloud.putBookmark(it, *fields(it)) }
        cloud.putOtherBookmark(1, *fields(1))
        phone.accounts.signOut()
        phone.delete(1)
        phone.messageCloses()

        phone.signsInAs(OTHER)
        phone.answerSignIn(lose = true)

        assertEquals(names(1), cloud.otherBookmarks.keys)
        assertEquals(setOf(1L), phone.ids())
        phone.accounts.signOut()
        phone.signsInAs(FIRST)
        assertEquals(names(2), cloud.bookmarks.keys)
    }

    @Test
    fun a_download_that_broke_off_half_way_leaves_the_phone_with_its_account() {
        val driver = CountingDriver()
        val phone = phone(file = null, driver = driver)
        phone.save(mark(9))
        cloud.putFolder(WORK, "Work", 1)
        driver.failOn = "SELECT * FROM bookmark WHERE id IN"
        cloud.putBookmark(1, *fields(1))
        assertEquals(LoginPhase.Failed, phone.signsInAs(FIRST))
        driver.failOn = null
        assertTrue("the folders had arrived", phone.allFolders().any { it.name == "Work" })

        phone.signsInAs(OTHER)

        assertEquals(Question(Unsent(setOf(9)), otherAccount = true), phone.account.signOutState.value)
        phone.answerSignIn(lose = false)
        assertTrue(cloud.otherBookmarks.isEmpty() && cloud.otherFolders.isEmpty())
    }

    private companion object {
        const val FILE = "phone-account-test.db"
        const val FIRST = "uid-1"
        const val OTHER = FakeCloud.OTHER_ACCOUNT
        const val WORK = 2L
    }
}

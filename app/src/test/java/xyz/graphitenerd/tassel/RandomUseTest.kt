package xyz.graphitenerd.tassel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Collections
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.Deletion
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.screens.SignOutUiState.Question

/**
 * Two phones of one account do random things with the same few links, with and without a connection,
 * a session or an app that stays open. After the last sync, no bookmark is lost that nobody deleted
 * after its last save or edit, and both phones and the cloud agree.
 *
 * The seeds are fixed. For a longer run, name others in the environment, `TASSEL_SEEDS=1000-1999`,
 * and use `--rerun`, as Gradle does not see that they changed.
 */
@RunWith(AndroidJUnit4::class)
class RandomUseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun no_bookmark_is_lost_that_nobody_deleted_after_its_last_save_or_edit() {
        val seeds = System.getenv("TASSEL_SEEDS")?.split("-")?.let { (from, to) ->
            from.toInt()..to.toInt()
        } ?: SEEDS
        val faults = seeds.flatMap { Run(it).faults() }
        assertEquals(emptyList<String>(), faults)
    }

    /**
     * What a person expects of the bookmark of [link] that phone [savedOn] made at [created]. It is
     * [wanted] when its last save or edit is later than its last delete; [events] counts all of them.
     */
    private class Expected(val link: String, val created: Long, val savedOn: Int) {
        var wanted = true
        var events = 0
    }

    /** An Undo that phone [phone] still offers, for [what]. */
    private class Offer(
        val phone: Int,
        val what: String,
        val undo: () -> Unit,
        val pass: () -> Unit = {}
    )

    private inner class Run(private val seed: Int) {
        private val random = Random(seed)

        /** When a page answers; apart from [random], so that a seed keeps its steps. */
        private val pages = Random(seed + 1_000_000)
        private val cloud = FakeCloud().apply {
            // Always there, as a phone removes nothing when it finds the cloud empty.
            putBookmark(1, "id" to 1L, "rawUrl" to STAYS, "folderId" to 1L, "creationDate" to 1L)
        }
        private val phones = Array(2) { phone(it, signedIn = false) }
        private val offline = BooleanArray(2)
        private val expected = mutableListOf<Expected>()
        private val offers = mutableListOf<Offer>()
        private val history = mutableListOf<String>()
        private var made = 0

        /** Each Undo that did not bring back what it should; one that fails says so on its thread. */
        private val lostUndos = Collections.synchronizedList(mutableListOf<String>())

        private fun file(i: Int) = "random-use-$i.db"

        private fun phone(i: Int, signedIn: Boolean) = Phone(cloud, signedIn, file(i))

        fun faults(): List<String> = try {
            begin()
            // Not long, as each later save or delete of a link hides what went wrong before it.
            repeat(random.nextInt(8, 25)) {
                val i = random.nextInt(2)
                cloud.offline = offline[i]
                awaitLaterTime()
                step(i)
                phones[i].settle()
                if (pages.nextBoolean()) pageAnswers(i)
                unite(i)
                // A connection that dropped in the middle stays away.
                offline[i] = cloud.offline
                cloud.writesUntilDrop = Int.MAX_VALUE
            }
            lastSync()
            check().map(::withHistory)
        } catch (e: Exception) {
            listOf(withHistory("$e at ${e.stackTrace.firstOrNull { "tassel" in it.className }}"))
        } finally {
            phones.forEach { it.close() }
            phones.indices.forEach { context.deleteDatabase(file(it)) }
        }

        private fun withHistory(fault: String) =
            "seed $seed: $fault\n  ${history.joinToString("\n  ")}"

        /** The account can have one of the links already, and each phone can know that. */
        private fun begin() {
            if (random.nextBoolean()) {
                cloud.putBookmark(
                    2,
                    "id" to 2L,
                    "rawUrl" to LINKS[0],
                    "title" to "first",
                    "folderId" to 1L,
                    "creationDate" to 2L
                )
                expected += Expected(LINKS[0], created = 2, savedOn = -1)
            }
            phones.indices.filter { random.nextBoolean() }
                .forEach { signIn(it, mayDrop = false) }
        }

        private fun say(i: Int, what: String) {
            val account = if (phones[i].accounts.hasUser()) "" else ", signed out"
            history += "phone $i${if (cloud.offline) ", offline" else ""}$account: $what"
        }

        // In an order that the seed decides alone: the ids are drawn at random.
        private fun rows(i: Int) =
            phones[i].all().filter { it.rawUrl != STAYS }.sortedBy { it.rawUrl }

        private fun folders(i: Int) = phones[i].allFolders().sortedBy { it.name }

        private fun step(i: Int) {
            val row = rows(i).randomOrNull(random)
            when (random.nextInt(22)) {
                in 0..4 -> save(i, LINKS.random(random))
                5 -> row?.let { edit(i, it) }
                6 -> row?.let { move(i, it) }
                in 7..10 -> row?.let { delete(i, it) }
                in 11..12 -> answer(i)
                13 -> row?.let { open(i, it) }
                14 -> folder(i)
                in 15..16 -> connection(i)
                17 -> closeAndStart(i)
                else -> if (phones[i].accounts.hasUser()) signOut(i) else signIn(i)
            }
        }

        private fun open(i: Int, row: Bookmark) {
            say(i, "opens ${row.rawUrl}")
            phones[i].open(row)
        }

        private fun expectedOf(row: Bookmark) = expected.single {
            it.link == row.rawUrl && it.created == row.creationDate
        }

        private fun changed(row: Bookmark) {
            val bookmark = expectedOf(row)
            bookmark.wanted = true
            bookmark.events++
        }

        /** What phone [i] saved of a link is one bookmark with the one that it has of it now. */
        private fun unite(i: Int) = rows(i).forEach { row ->
            val stays = expectedOf(row)
            val others = expected.filter { it.link == row.rawUrl && it.savedOn == i && it != stays }
            if (others.any { it.wanted }) stays.wanted = true
            others.forEach { it.wanted = false }
        }

        private fun save(i: Int, link: String) {
            val new = Bookmark(
                rawUrl = link,
                title = "saved ${made++}",
                folderId = folders(i).random(random).id
            )
            val bookmarks = phones[i].bookmarks
            val taken = runBlocking { bookmarks.saveIfFree(new, isNew = true) }
            bookmarks.sendToCloud()
            say(i, "saves $link as ${new.title}" + if (taken == null) "" else ", known already")
            if (taken != null) return changed(taken)
            val saved = Expected(link, new.creationDate, savedOn = i).also { expected += it }
            offers += Offer(i, "the save of $link", undo = {
                runBlocking { bookmarks.takeBackSave(new.id) }
                saved.wanted = false
            })
        }

        /** What the page of a new bookmark says arrives late; that is no save and no edit of it. */
        private fun pageAnswers(i: Int) {
            val row = rows(i).filter { it.desc == null }.randomOrNull(pages) ?: return
            say(i, "gets the page of ${row.rawUrl}")
            runBlocking { phones[i].bookmarks.fillIn(row.id) { it.copy(desc = "Page text") } }
            phones[i].bookmarks.sendToCloud()
            phones[i].settle()
        }

        private fun edit(i: Int, row: Bookmark) {
            val title = "edited ${made++}"
            say(i, "edits ${row.rawUrl} to $title")
            runBlocking { phones[i].bookmarks.edit(row.id, row) { it.copy(title = title) } }
            phones[i].bookmarks.sendToCloud()
            changed(row)
        }

        private fun move(i: Int, row: Bookmark) {
            val folder = folders(i).random(random)
            say(i, "moves ${row.rawUrl} to ${folder.name}")
            val moved = runBlocking { phones[i].bookmarks.moveBookmarks(listOf(row.id), folder.id) }
            if (moved > 0) changed(row)
        }

        private fun delete(i: Int, row: Bookmark) {
            // The link, when this phone knows it from the cloud, otherwise this bookmark alone.
            val isLink = row.linkDownloaded && row.cloudOf != null
            say(i, "deletes ${row.rawUrl}, ${if (isLink) "the link" else "its own"}")
            val gone = expected.filter {
                it.link == row.rawUrl && (isLink || it.created == row.creationDate)
            }
            val before = gone.map { Triple(it, it.wanted, it.events + 1) }
            gone.forEach {
                it.wanted = false
                it.events++
            }
            val deletion = runBlocking { phones[i].bookmarks.delete(listOf(row.id)) }
            val what = "the delete of ${row.rawUrl}"
            offer(i, what, deletion) {
                // Another one of the link is there when that was saved again meanwhile.
                val ofLink = phones[i].all().filter { it.rawUrl == row.rawUrl }
                if (ofLink.isEmpty()) lostUndos += "$what brought nothing back"
                val isBack = ofLink.any { it.creationDate == row.creationDate }
                // What came after the delete holds.
                before.filter { (it, _, events) -> isBack && it.events == events }
                    .forEach { (it, wanted) -> it.wanted = wanted }
            }
        }

        private fun offer(i: Int, what: String, deletion: Deletion, undone: () -> Unit) {
            val phone = phones[i]
            val offer = Offer(
                i,
                what,
                undo = {
                    phone.bookmarks.undoDelete(deletion) { lostUndos += "$what failed" }
                    phone.settle()
                    undone()
                },
                pass = { phone.bookmarks.deleteStands(deletion) }
            )
            if (random.nextBoolean()) offers += offer else offer.pass()
        }

        /** Taps an Undo that phone [i] offers, or lets its message pass. */
        private fun answer(i: Int) {
            val offer = offers.filter { it.phone == i }.randomOrNull(random) ?: return
            offers -= offer
            val taps = random.nextInt(3) > 0
            say(offer.phone, "${if (taps) "undoes" else "lets stand"} ${offer.what}")
            if (taps) offer.undo() else offer.pass()
        }

        private fun folder(i: Int) {
            val folders = folders(i).filter { it.id != HOME_FOLDER_ID }
            if (folders.size < 2 || random.nextBoolean()) {
                val name = "Folder ${made++}"
                say(i, "makes $name")
                phones[i].folder(name)
            } else {
                val folder = folders.random(random)
                say(i, "deletes ${folder.name}")
                val deletion =
                    runBlocking { phones[i].bookmarks.delete(emptyList(), listOf(folder.id)) }
                val what = "the delete of ${folder.name}"
                offer(i, what, deletion) {
                    if (folders(i).none { it.name == folder.name }) {
                        lostUndos += "$what brought nothing back"
                    }
                }
            }
        }

        private fun connection(i: Int) {
            if (!cloud.offline) {
                cloud.offline = true
                return say(i, "loses its connection")
            }
            cloud.offline = false
            if (random.nextInt(3) == 0) cloud.writesUntilDrop = random.nextInt(4)
            say(i, "has a connection, for ${cloud.writesUntilDrop} writes")
            phones[i].started()
        }

        private fun closeAndStart(i: Int) {
            say(i, "is closed and starts again")
            val signedIn = phones[i].accounts.hasUser()
            offers.removeAll { it.phone == i }
            phones[i].close()
            phones[i] = phone(i, signedIn)
            phones[i].started()
        }

        private fun signIn(i: Int, mayDrop: Boolean = true) {
            if (mayDrop && random.nextInt(4) == 0) cloud.writesUntilDrop = random.nextInt(4)
            say(i, "signs in: ${phones[i].signIn()}")
        }

        private fun signOut(i: Int) {
            val rows = rows(i).associateBy { it.id }
            offers.removeAll { it.phone == i }
            val question = phones[i].signOut() as? Question
            val lose = random.nextBoolean()
            say(i, "signs out" + if (question == null) "" else ", and may lose something: $lose")
            if (question == null) return
            phones[i].answer(lose)
            if (lose) {
                question.unsent.bookmarks.mapNotNull { rows[it] }
                    .forEach { expectedOf(it).wanted = false }
            }
        }

        private fun lastSync() {
            cloud.offline = false
            repeat(2) {
                for (i in listOf(0, 1).shuffled(random)) {
                    val phone = phones[i]
                    phone.connect()
                    if (phone.accounts.hasUser()) {
                        val end = phone.signOut()
                        if (end is Question) error("phone $i asks at the last sign-out: $end")
                    }
                    say(i, "syncs at the end: ${phone.signIn()}")
                }
            }
            // What the last one brought.
            phones.forEach {
                it.signOut()
                it.signIn()
            }
        }

        private fun check(): List<String> {
            val (one, two) = phones.map { phone ->
                val names = phone.allFolders().associate { it.id to it.name }
                phone.all().associate { it.rawUrl to (it.title to names[it.folderId]) }
            }
            val folders = cloud.folders.mapKeys { it.key.toLong() } + (HOME_FOLDER_ID to emptyMap())
            val lost = expected.filter { it.wanted && it.link !in one }.map { it.link }.distinct()
            val inCloud = cloud.bookmarks.values.map { it["rawUrl"] }.toSet()
            val strays = cloud.bookmarks.values.filter { it["folderId"] !in folders }
            return listOfNotNull(
                "an Undo is lost: $lostUndos".takeIf { lostUndos.isNotEmpty() },
                "lost: $lost".takeIf { lost.isNotEmpty() },
                "the phones differ: $one and $two".takeIf { one != two },
                "the cloud has $inCloud and a phone ${one.keys}".takeIf { inCloud != one.keys },
                "in a folder that is gone: $strays".takeIf { strays.isNotEmpty() }
            )
        }
    }

    private companion object {
        /**
         * 15 and 55 fail when the Undo of a bookmark is lost, and 885 when that of a folder is. The
         * last four fail when a delete may take what another phone saved, or saved again.
         */
        val SEEDS = listOf(1, 2, 3, 4, 15, 55, 885, 44, 63, 76, 79)
        const val STAYS = "https://random.example/stays"
        val LINKS = List(2) { "https://random.example/$it" }
    }
}

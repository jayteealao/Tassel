package xyz.graphitenerd.tassel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.graphitenerd.tassel.data.repository.mergeFolders
import xyz.graphitenerd.tassel.data.repository.newest
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder

/** What wins when the phone and the cloud differ, without a database or a cloud. */
class NewestChangeTest {
    private val base =
        Bookmark(
            id = 1,
            rawUrl = "https://a.example",
            folderId = 1,
            creationDate = 100,
            synced = true
        )
    private val home = BookmarkFolder(1, "home", null)

    private fun winner(phone: Bookmark, cloud: Bookmark) =
        newest(phone.copy(title = "phone"), cloud.copy(title = "cloud")).title

    @Test
    fun the_later_change_wins_and_no_time_counts_as_the_creation_date() {
        assertEquals("phone", winner(base.copy(changedAt = 201), base.copy(changedAt = 200)))
        assertEquals(
            "cloud",
            winner(base.copy(changedAt = 200, synced = false), base.copy(changedAt = 201))
        )
        assertEquals("phone", winner(base.copy(changedAt = 101), base))
        assertEquals("cloud", winner(base.copy(synced = false), base.copy(changedAt = 101)))
        // Changed at its creation date, and older than the cloud's: waiting does not help.
        assertEquals("cloud", winner(base.copy(changedAt = 99, synced = false), base))
    }

    @Test
    fun at_the_same_time_the_one_that_waits_wins() {
        val changed = base.copy(changedAt = 200)
        assertEquals("phone", winner(changed.copy(synced = false), changed))
        assertEquals("cloud", winner(changed, changed))
        // Neither has a time: the creation date does not decide.
        assertEquals("phone", winner(base.copy(synced = false), base.copy(creationDate = 900)))
        assertEquals("cloud", winner(base.copy(creationDate = 900), base))
    }

    @Test
    fun a_link_saved_again_leaves_the_first_bookmark_and_only_brings_a_folder_chosen_later() {
        val first = base.copy(title = "First", isFavorite = true, changedAt = 300)
        val again = base.copy(id = 2, title = "Again", creationDate = 900, asSaved = true)
        val chosen = again.copy(folderId = 7, changedAt = 950)
        val inFolder = first.copy(folderId = 7, changedAt = 950, joined = true)
        // Saved again after its last change: an older delete does not take it.
        val kept = first.copy(savedAgainAt = 900, joined = true)
        val changedSince = first.copy(changedAt = 960)
        val edited = chosen.copy(asSaved = false)

        // The same on either side.
        for ((one, other, stays) in listOf(
            Triple(first, again, kept),
            Triple(first, chosen, inFolder),
            Triple(changedSince, chosen, changedSince.copy(joined = true)),
            Triple(first, edited, edited.copy(joined = true))
        )) {
            assertEquals(stays, newest(one, other))
            assertEquals(stays, newest(other, one))
        }
        // The same bookmark on two phones: the newest change, as always.
        assertEquals(chosen, newest(again, chosen))
        assertEquals(chosen, newest(chosen, again))
    }

    @Test
    fun an_open_survives_on_the_side_that_loses() {
        val phone = base.copy(isRead = true, openCount = 2, lastOpened = 50)
        val cloud = base.copy(changedAt = 200, title = "cloud", openCount = 5)

        assertEquals(cloud.copy(isRead = true, lastOpened = 50), newest(phone, cloud))
        assertEquals(cloud.copy(isRead = true, lastOpened = 50), newest(cloud, phone))
    }

    @Test
    fun folders_that_two_phones_moved_into_each_other_stay_reachable() {
        fun cloud(id: Long, parent: Long) =
            BookmarkFolder(id, "F$id", parent, synced = true, cloudOf = "uid-1")
        // The cloud has 6 in 5; this phone moved 5 into 6 meanwhile.
        val merged = mergeFolders(
            phone = listOf(home, cloud(5, 6).copy(synced = false), cloud(6, 1)),
            cloud = listOf(cloud(5, 1), cloud(6, 5))
        )
        assertReachable(merged, 3)

        // A loop and a missing parent that are in the cloud already, on a new phone.
        assertReachable(
            mergeFolders(
                listOf(home),
                listOf(
                    cloud(5, 6),
                    cloud(6, 7),
                    cloud(7, 5),
                    cloud(8, 5),
                    cloud(9, 404),
                    cloud(10, 10)
                )
            ),
            7
        )
    }

    /** Each folder leads to Home, comes after its parent, and none is lost. */
    private fun assertReachable(folders: List<BookmarkFolder>, count: Int) {
        assertEquals(count, folders.map { it.id }.toSet().size)
        assertEquals(home, folders.first())
        folders.drop(1).forEachIndexed { index, folder ->
            assertTrue("$folder", folders.take(index + 1).any { it.id == folder.parentId })
        }
    }
}

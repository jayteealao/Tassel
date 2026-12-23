package xyz.graphitenerd.tassel

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.navigation.popToFolder
import xyz.graphitenerd.tassel.navigation.replaceGoneFolder

/** A crumb or Up edits the folder entries at the top of the back stack, as system back would. */
class FolderStackTest {

    private fun stack(vararg keys: NavKey): MutableList<NavKey> = keys.toMutableList()

    private fun folders(vararg ids: Long): Array<NavKey> =
        ids.map { TasselRoute.Folders(it) }.toTypedArray()

    @Test
    fun up_from_a_folder_pops_one_entry_like_back() {
        val back = stack(TasselRoute.Recents, *folders(1, 2, 3))

        back.popToFolder(listOf(1, 2, 3), 2)

        assertEquals(listOf(TasselRoute.Recents, *folders(1, 2)), back)
    }

    @Test
    fun a_crumb_pops_every_entry_above_it() {
        val back = stack(*folders(1, 2, 3, 7))

        back.popToFolder(listOf(1, 2, 3, 7), 1)

        assertEquals(listOf(*folders(1)), back)
    }

    @Test
    fun a_stack_that_disagrees_with_the_path_is_rebuilt_from_the_path() {
        // Opened from a link straight into folder 7; its path is Home / Work / Reading / 7.
        val back = stack(TasselRoute.Recents, *folders(7))

        back.popToFolder(listOf(1, 2, 3, 7), 2)

        assertEquals(listOf(TasselRoute.Recents, *folders(1, 2)), back)
    }

    @Test
    fun entries_below_the_folders_are_never_touched() {
        val back = stack(TasselRoute.Settings, TasselRoute.Recents, *folders(1, 2))

        back.popToFolder(listOf(1, 2), 1)

        assertEquals(listOf(TasselRoute.Settings, TasselRoute.Recents, *folders(1)), back)
    }

    @Test
    fun a_stack_with_no_folder_on_top_is_left_alone() {
        val back = stack(*folders(1), TasselRoute.Settings)

        back.popToFolder(listOf(1, 2), 1)

        assertEquals(listOf(*folders(1), TasselRoute.Settings), back)
    }

    @Test
    fun a_target_outside_the_path_changes_nothing() {
        val back = stack(*folders(1, 2))

        back.popToFolder(listOf(1, 2), 99)

        assertEquals(listOf(*folders(1, 2)), back)
    }

    @Test
    fun a_deleted_folder_whose_parent_is_below_it_is_popped_like_back() {
        val back = stack(TasselRoute.Recents, *folders(1, 2, 3))

        back.replaceGoneFolder(TasselRoute.Folders(3), 2)

        assertEquals(listOf(TasselRoute.Recents, *folders(1, 2)), back)
    }

    @Test
    fun a_deleted_folder_opened_alone_is_replaced_by_its_parent() {
        val back = stack(TasselRoute.Recents, *folders(7))

        back.replaceGoneFolder(TasselRoute.Folders(7), 1)

        assertEquals(listOf(TasselRoute.Recents, *folders(1)), back)
    }
}

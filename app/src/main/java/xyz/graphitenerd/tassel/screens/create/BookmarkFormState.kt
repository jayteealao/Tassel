package xyz.graphitenerd.tassel.screens.create

import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.HOME_FOLDER_ID

/**
 * The fields of Add and Edit Bookmark. [editId] is the bookmark being edited, or 0 for a new one;
 * [loading] is true while that bookmark is read, before its fields show.
 */
data class BookmarkFormState(
    val address: String = "",
    val title: String = "",
    val folderId: Long = HOME_FOLDER_ID,
    val folderLabel: String = FolderSheetCopy.HOME,
    val editId: Long = 0L,
    val loading: Boolean = false
) {
    val isEdit: Boolean get() = editId != 0L
}

/** What a person (or the screen's start) does to the form. */
sealed interface FormEvent {
    data class AddressChanged(val address: String) : FormEvent
    data class TitleChanged(val title: String) : FormEvent
    data class FolderChosen(val folderId: Long, val label: String) : FormEvent

    /** Fills the form with a stored bookmark to edit. */
    data class Loaded(
        val editId: Long,
        val address: String,
        val title: String,
        val folderId: Long,
        val folderLabel: String
    ) : FormEvent

    data object Reset : FormEvent
}

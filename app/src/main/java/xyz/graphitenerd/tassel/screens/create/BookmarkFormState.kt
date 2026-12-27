package xyz.graphitenerd.tassel.screens.create

import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy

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
    val loading: Boolean = false,
    /** The title that the form took from a page, and the link of that page; null when it took none. */
    val pageTitle: PageTitle? = null
) {
    val isEdit: Boolean get() = editId != 0L

    /** What the Link field holds: nothing, a web link, or text that is not one. */
    val linkCheck: LinkCheck get() = checkLink(address)

    /** The Link field's error, shown while its text is not a web link. */
    val linkError: String? get() = if (linkCheck == LinkCheck.Invalid) LINK_ERROR else null

    /** Save is on once the link is a web link and the bookmark to edit has loaded. */
    val canSave: Boolean get() = linkCheck is LinkCheck.Valid && !loading

    /** The title for a bookmark of [link]; null when it is blank, or still that of another page. */
    fun titleFor(link: String): String? = title.takeUnless {
        it.isBlank() || (pageTitle != null && pageTitle.title == it && pageTitle.link != link)
    }
}

/** The [title] of the page of [link]. */
data class PageTitle(val link: String, val title: String)

/** What a person (or the screen's start) does to the form. */
sealed interface FormEvent {
    data class AddressChanged(val address: String) : FormEvent

    /**
     * The page of [link] is asked for, or answered with [title]. It goes into a blank Title field; the
     * title of the page of another link goes out of it.
     */
    data class PageRead(val link: String, val title: String?) : FormEvent
    data class FolderChosen(val folderId: Long, val label: String) : FormEvent

    /** Fills the form with a stored bookmark to edit. */
    data class Loaded(
        val editId: Long,
        val address: String,
        val title: String,
        val folderId: Long,
        val folderLabel: String
    ) : FormEvent
}

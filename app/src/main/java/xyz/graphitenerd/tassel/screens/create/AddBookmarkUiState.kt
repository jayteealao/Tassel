package xyz.graphitenerd.tassel.screens.create

import xyz.graphitenerd.tassel.model.Bookmark

data class AddBookmarkUiState(
    val isFetchingMetadata: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: SaveError? = null,
    val bookmarkSaved: Boolean = false
)

/** Why the form was not saved. */
sealed interface SaveError {
    /** The phone could not store it. */
    data object NotStored : SaveError

    /** The bookmark to edit no longer exists. */
    data object Gone : SaveError

    /** The bookmark [saved], in the folder [folderLabel], has the link already; it was not changed. */
    data class LinkTaken(val saved: Bookmark, val folderLabel: String) : SaveError
}

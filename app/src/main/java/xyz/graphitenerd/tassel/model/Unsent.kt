package xyz.graphitenerd.tassel.model

/**
 * What only this phone has.
 *
 * @property bookmarks The ids of the bookmarks that are new or changed, or not known to be in a cloud
 * @property folders The ids of the folders that are new or moved
 * @property deletes Whether a delete still has to reach the cloud; it stays stored for its account
 */
data class Unsent(
    val bookmarks: Set<Long> = emptySet(),
    val folders: Set<Long> = emptySet(),
    val deletes: Boolean = false
) {
    /** Whether [other] holds nothing that is not here. */
    operator fun contains(other: Unsent): Boolean = bookmarks.containsAll(other.bookmarks) &&
        folders.containsAll(other.folders) && (deletes || !other.deletes)
}

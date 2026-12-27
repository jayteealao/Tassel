package xyz.graphitenerd.tassel.data.repository

import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FIRST_RANDOM_FOLDER_ID
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/**
 * What stays of one bookmark that the phone and the cloud both have. The newest change wins as a
 * whole. An open is no change: the higher count, the later time and a read mark stay either way.
 */
internal fun newest(phone: Bookmark, cloud: Bookmark): Bookmark =
    (if (phoneWins(phone, cloud)) phone else cloud).copy(
        isRead = phone.isRead || cloud.isRead,
        openCount = maxOf(phone.openCount, cloud.openCount),
        lastOpened = listOfNotNull(phone.lastOpened, cloud.lastOpened).maxOrNull()
    )

private fun phoneWins(phone: Bookmark, cloud: Bookmark): Boolean = when {
    // Both from before changes had a time: the one that waits to be sent wins.
    phone.changedAt == null && cloud.changedAt == null -> !phone.synced

    phone.lastChange() == cloud.lastChange() -> !phone.synced

    else -> phone.lastChange() > cloud.lastChange()
}

/** Whether the change that [cloud] holds is this one, opens aside. */
internal fun Bookmark.sameChange(cloud: Bookmark): Boolean = copy(
    folderId = folderId ?: HOME_FOLDER_ID,
    synced = cloud.synced,
    isRead = cloud.isRead,
    openCount = cloud.openCount,
    lastOpened = cloud.lastOpened,
    openWaits = cloud.openWaits
) == cloud

internal fun Bookmark.sameOpens(cloud: Bookmark): Boolean =
    isRead == cloud.isRead && openCount == cloud.openCount && lastOpened == cloud.lastOpened

/**
 * Whether [phone] and [cloud], which have the same id, are the same folder. Earlier versions number
 * the folders of every phone 1, 2, 3, so an id alone says nothing. The app cannot rename a folder:
 * another name is another folder. In another place it is the same one only when this phone knows it
 * from the cloud, or when its id was drawn at random.
 */
internal fun sameFolder(phone: BookmarkFolder, cloud: BookmarkFolder): Boolean =
    phone.name == cloud.name &&
        (phone.parentId == cloud.parentId || phone.inCloud || phone.id >= FIRST_RANDOM_FOLDER_ID)

/**
 * The folders that the phone holds after a download, a parent before its subfolders. No id of [phone]
 * may be another folder's in [cloud]. A place that waits to be sent stays, and a folder whose
 * parent is gone, or that is inside itself after moves on two phones, goes to Home.
 */
internal fun mergeFolders(
    phone: List<BookmarkFolder>,
    cloud: List<BookmarkFolder>
): List<BookmarkFolder> {
    val here = phone.associateBy { it.id }
    val merged = phone.map { it.copy(synced = false, inCloud = false) }
        .associateByTo(LinkedHashMap()) { it.id }
    for (folder in cloud) {
        val row = here[folder.id]
        val movedHere = row != null && !row.synced && row.parentId != folder.parentId
        merged[folder.id] = if (movedHere) row.copy(inCloud = true) else folder
    }
    // Home is the same on every phone and never sent.
    val home = here[HOME_FOLDER_ID]?.also { merged[it.id] = it }

    val placed = LinkedHashMap<Long, BookmarkFolder>()
    fun place(folder: BookmarkFolder, below: Set<Long>) {
        if (folder.id in placed) return
        val parent = folder.parentId?.let { merged[it] }
        val lost = folder.parentId != null && (parent == null || parent.id in below)
        if (parent != null && !lost) place(parent, below + folder.id)
        // In a loop of folders, the way up has placed this one already.
        placed.getOrPut(folder.id) {
            if (lost) folder.copy(parentId = HOME_FOLDER_ID, synced = false) else folder
        }
    }
    home?.let { place(it, emptySet()) }
    merged.values.forEach { place(it, setOf(it.id)) }
    return placed.values.toList()
}

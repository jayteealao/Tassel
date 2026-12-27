package xyz.graphitenerd.tassel.data.repository

import xyz.graphitenerd.tassel.data.WaitingDelete
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FIRST_RANDOM_FOLDER_ID
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/**
 * What stays of one bookmark that the phone and the cloud both have. The newest change wins as a
 * whole. An open is no change: the higher count, the later time and a read mark stay either way.
 *
 * Two dates of creation mean that a link was saved again where nobody knew the first bookmark. Such a
 * save is no change of it: the first one stays, and only takes the folder that was chosen for the
 * other since. Once more of the new save was changed than its folder, the newest change wins again.
 * In each case the time of the last save stays, as a delete that is older than that takes nothing.
 */
internal fun newest(phone: Bookmark, cloud: Bookmark): Bookmark {
    val (first, again) = if (phone.creationDate < cloud.creationDate) phone to cloud else cloud to phone
    return when {
        again.asSaved && first.creationDate != again.creationDate ->
            first.withFolderChosenFor(again).withOpensOf(again)

        phoneWins(phone, cloud) -> phone.withOpensOf(cloud)

        else -> cloud.withOpensOf(phone)
    }.withSavesOf(phone, cloud)
}

/**
 * This one of the two versions, with what is known of the saves of its link: when the last one was,
 * and whether two phones made one each.
 */
internal fun Bookmark.withSavesOf(phone: Bookmark, cloud: Bookmark): Bookmark {
    val laterSave = maxOf(phone.creationDate, cloud.creationDate)
        .takeIf { phone.creationDate != cloud.creationDate && it > lastChange() }
    val saves = listOfNotNull(phone.savedAgainAt, cloud.savedAgainAt, laterSave)
    val twoSaves = phone.joined || cloud.joined || phone.creationDate != cloud.creationDate
    return copy(
        savedAgainAt = saves.maxOrNull(),
        joined = if (phone.rawUrl == cloud.rawUrl) twoSaves else joined
    )
}

/** This bookmark in the folder of [again], when that was chosen after the last change of this one. */
private fun Bookmark.withFolderChosenFor(again: Bookmark): Bookmark {
    val chosenAt = again.changedAt ?: return this
    return if (chosenAt > lastChange()) copy(folderId = again.folderId, changedAt = chosenAt) else this
}

private fun phoneWins(phone: Bookmark, cloud: Bookmark): Boolean = when {
    // Both from before changes had a time: the one that waits to be sent wins.
    phone.changedAt == null && cloud.changedAt == null -> !phone.synced

    phone.lastChange() == cloud.lastChange() -> !phone.synced

    else -> phone.lastChange() > cloud.lastChange()
}

/**
 * Whether nobody knows if the phone or the cloud has the newer content. An earlier version marked this
 * bookmark as sent, also when its upload was lost, and no change of it on either side has a time.
 */
internal fun Bookmark.unclearAgainst(cloud: Bookmark): Boolean =
    hasUnprovenMark() && cloud.changedAt == null && content() != cloud.content()

/** Whether the change that [cloud] holds is this one, opens aside. */
internal fun Bookmark.sameChange(cloud: Bookmark): Boolean = copy(
    folderId = folderId ?: HOME_FOLDER_ID,
    synced = cloud.synced,
    isRead = cloud.isRead,
    openCount = cloud.openCount,
    lastOpened = cloud.lastOpened,
    openWaits = cloud.openWaits,
    cloudOf = cloud.cloudOf,
    linkDownloaded = cloud.linkDownloaded,
    asSaved = cloud.asSaved
) == cloud

/**
 * Whether the delete wins over the copy that the cloud has: that one is what was deleted, and nobody
 * changed or saved it since. A delete of a link means every bookmark of it. Any other means the one
 * that this phone saved, and not one that the save of another phone went into since.
 */
internal fun WaitingDelete.beats(cloud: Bookmark): Boolean {
    val isMeant = when (rawUrl) {
        null -> id == cloud.id && !cloud.joined
        else -> id == cloud.id || rawUrl == cloud.rawUrl
    }
    return kind == WaitingDelete.BOOKMARK && isMeant && cloud.lastWanted() <= deletedAt
}

/** The same for a folder, which has no time of a change; another name is another folder. */
internal fun WaitingDelete.beats(cloud: BookmarkFolder): Boolean =
    kind == WaitingDelete.FOLDER && id == cloud.id && name == cloud.name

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
        (
            phone.parentId == cloud.parentId || phone.id >= FIRST_RANDOM_FOLDER_ID ||
                (phone.cloudOf != null && phone.cloudOf == cloud.cloudOf)
            )

/** Whether [account]'s cloud is known to have held this folder, and it has not changed here since. */
internal fun BookmarkFolder.unchangedSince(account: String): Boolean = synced && cloudOf == account

/**
 * The folders that the phone holds after a download, a parent before its subfolders. No id of [phone]
 * may be another folder's in [cloud]. A place that waits to be sent stays, and a folder whose
 * parent is gone, or that is inside itself after moves on two phones, goes to Home. One that the cloud
 * lacks waits to be sent, except those that [deletedThere] names: they keep their marks.
 */
internal fun mergeFolders(
    phone: List<BookmarkFolder>,
    cloud: List<BookmarkFolder>,
    deletedThere: (BookmarkFolder) -> Boolean = { false }
): List<BookmarkFolder> {
    val here = phone.associateBy { it.id }
    val merged = phone.map { if (deletedThere(it)) it else it.copy(synced = false, cloudOf = null) }
        .associateByTo(LinkedHashMap()) { it.id }
    for (folder in cloud) {
        val row = here[folder.id]
        val movedHere = row != null && !row.synced && row.parentId != folder.parentId
        merged[folder.id] = if (movedHere) row.copy(cloudOf = folder.cloudOf) else folder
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

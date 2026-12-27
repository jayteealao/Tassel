package xyz.graphitenerd.tassel.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import java.util.UUID

@Entity(
    foreignKeys = [
        ForeignKey(
            entity = BookmarkFolder::class,
            parentColumns = arrayOf("id"),
            childColumns = arrayOf("folderId")
        )
    ],
    // Not unique: an id clash in stored data must never stop the app from opening.
    indices = [Index("folderId"), Index("creation_date"), Index("id")],
    primaryKeys = ["rawUrl"]
)
data class Bookmark(
    var id: Long = UUID.randomUUID().mostSignificantBits,
    var rawUrl: String,
    var url: String? = null,
    var title: String? = null,
    var desc: String? = null,
    var imageUrl: String? = null,
    var name: String? = null,
    var mediaType: String? = null,
    var favIcon: String? = null,
    var folderId: Long? = null,
    @ColumnInfo(name = "creation_date")
    var creationDate: Long = System.currentTimeMillis(),
    /** False while a change of this bookmark still has to be sent to the cloud. */
    @ColumnInfo(defaultValue = true.toString())
    var synced: Boolean = false,
    // Smart Collections fields
    @ColumnInfo(defaultValue = "0")
    var isRead: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    var isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    var openCount: Int = 0,
    @ColumnInfo(name = "last_opened")
    var lastOpened: Long? = null,
    /** When a person last changed it; null for one from before version 5 of the database. */
    @ColumnInfo(name = "changed_at")
    var changedAt: Long? = null,
    /** True while an open still has to be sent. An open is no change, so it has a mark of its own. */
    @ColumnInfo(name = "open_waits", defaultValue = "0")
    var openWaits: Boolean = false,
    /** The account whose cloud is known to have held it; null when none is. */
    @ColumnInfo(name = "cloud_of")
    var cloudOf: String? = null,
    /**
     * True once a download found this link in the cloud of [cloudOf]. The upload of this phone alone
     * leaves it false: another phone can have saved the same link, and nobody here has seen that.
     */
    @ColumnInfo(name = "link_downloaded", defaultValue = "0")
    var linkDownloaded: Boolean = false,
    /**
     * True from the save of a new link until a person changes more of it than its folder. The page
     * preview that fills in by itself is no such change. The cloud has this mark too.
     */
    @ColumnInfo(name = "as_saved", defaultValue = "0")
    var asSaved: Boolean = false,
    /**
     * When its link was last saved again, here or on a phone that did not know it; null when it was
     * not since the last change. It is no change, so it beats no edit, but an older delete does not
     * take the bookmark. The cloud has this time too.
     */
    @ColumnInfo(name = "saved_again_at")
    var savedAgainAt: Long? = null,
    /**
     * True once two bookmarks of its link, which two phones saved, became this one. A phone that does
     * not know that, and deletes only its own, does not mean this one then. The cloud has this too.
     */
    @ColumnInfo(name = "joined", defaultValue = "0")
    var joined: Boolean = false
) {
    /** The time that decides which of two versions is newer. */
    fun lastChange(): Long = changedAt ?: creationDate

    /** When somebody last changed or saved it. A delete has to be later than that. */
    fun lastWanted(): Long = maxOf(lastChange(), savedAgainAt ?: lastChange())

    /**
     * Whether only the mark of an earlier version says that it was sent, which proves nothing, and
     * it has no time of a change. Then nobody knows whether the cloud has newer content.
     */
    fun hasUnprovenMark(): Boolean = synced && cloudOf == null && !asSaved && changedAt == null

    /**
     * Whether nobody changed it or saved it again since its first save. When a cloud has held it and
     * it waits to be sent, that is only for its page preview, which came later.
     */
    fun neverChanged(): Boolean = asSaved && changedAt == null && savedAgainAt == null

    /**
     * What a person sees and changes. Only a change of this gives the bookmark a new time. A blank
     * text is the same as none, as in the cloud, and no folder is Home.
     */
    fun content(): List<Any?> =
        listOf(rawUrl, url, title, desc, imageUrl, name, mediaType, favIcon)
            .map { text -> text?.takeIf { it.isNotBlank() } } +
            listOf(folderId ?: HOME_FOLDER_ID, isFavorite)

    /** This bookmark with the opens of [other]: the higher count, the later time, a read mark. */
    fun withOpensOf(other: Bookmark): Bookmark = copy(
        isRead = isRead || other.isRead,
        openCount = maxOf(openCount, other.openCount),
        lastOpened = listOfNotNull(lastOpened, other.lastOpened).maxOrNull()
    )
}

/** A change of one bookmark that an Undo can take back: the row before it, and the row after it. */
data class BookmarkChange(val before: Bookmark, val after: Bookmark) {
    /**
     * What the Undo makes of [now], the row that the phone has; null when there is nothing to take
     * back. Where [folders] no longer has the folder of [before], the bookmark goes to Home.
     *
     * When the change never got to the cloud, the row is as before, with its old time and marks: it
     * is no newer than it was. When it did, the Undo is later than that change by the smallest step,
     * so it wins over it and over nothing that another phone changed since. A row that got another
     * change meanwhile keeps that one, and only goes back to its folder. So does one whose page
     * preview filled in meanwhile, which gives no new time. That, and a new save of the link, marks
     * the row as not sent, so only [neverSent] says then that the change did not get to the cloud.
     */
    fun undone(now: Bookmark, folders: Set<Long>, neverSent: Boolean = false): Bookmark? {
        val folder = before.folderId.takeIf { it == null || it in folders } ?: HOME_FOLDER_ID
        val untouched = now.changedAt == after.changedAt
        val filledIn = untouched &&
            now.copy(folderId = after.folderId).content() != after.content()
        val back = when {
            filledIn -> now.copy(changedAt = before.changedAt)

            untouched -> before.copy(
                openWaits = now.openWaits,
                cloudOf = now.cloudOf,
                linkDownloaded = now.linkDownloaded,
                joined = now.joined,
                savedAgainAt = when (now.savedAgainAt) {
                    after.savedAgainAt -> before.savedAgainAt
                    else -> now.savedAgainAt
                }
            ).withOpensOf(now)

            now.folderId == after.folderId -> now

            else -> return null
        }.copy(folderId = if (before.folderId == null && folder == HOME_FOLDER_ID) null else folder)
        val asBefore = untouched && folder == (before.folderId ?: HOME_FOLDER_ID)
        val waitsForMore = filledIn || now.savedAgainAt != after.savedAgainAt
        val sent = now.synced || (waitsForMore && !neverSent)
        return when {
            back.content() == now.content() -> null
            asBefore && !sent -> back
            else -> back.copy(changedAt = now.lastChange() + 1, synced = false)
        }
    }
}

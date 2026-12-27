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
    var linkDownloaded: Boolean = false
) {
    /** The time that decides which of two versions is newer. */
    fun lastChange(): Long = changedAt ?: creationDate
}

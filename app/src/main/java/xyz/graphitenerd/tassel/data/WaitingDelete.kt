package xyz.graphitenerd.tassel.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity

/**
 * A delete that still has to reach the cloud, kept so that it survives the app being closed.
 *
 * @property kind [BOOKMARK] or [FOLDER]; the two number their rows apart
 * @property id The id of what was deleted, which is also the name of its cloud document
 * @property rawUrl The link of a deleted bookmark, as the cloud can hold one link in two documents
 * @property deletedAt When it was deleted: a change made later wins over the delete
 */
@Entity(tableName = "waiting_delete", primaryKeys = ["kind", "id"])
data class WaitingDelete(
    val kind: String,
    val id: Long,
    val rawUrl: String?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long
) {
    companion object {
        const val BOOKMARK = "bookmark"
        const val FOLDER = "folder"
    }
}

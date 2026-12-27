package xyz.graphitenerd.tassel.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

/**
 * A delete that still has to reach the cloud, kept so that it survives the app being closed.
 *
 * @property kind [BOOKMARK] or [FOLDER]; the two number their rows apart
 * @property id The id of what was deleted, which is also the name of its cloud document
 * @property account The account whose cloud it is meant for; null when the phone knew none, and then
 * the next account that signs in
 * @property rawUrl The link of a deleted bookmark, as the cloud can hold one link in two documents;
 * null without an [account], as that cloud can have the link from somewhere else
 * @property name The name of a deleted folder, as another folder can have its id in the cloud
 * @property deletedAt When it was deleted: a change made later wins over the delete
 */
@Entity(tableName = "waiting_delete", primaryKeys = ["kind", "id"])
data class WaitingDelete(
    val kind: String,
    val id: Long,
    val account: String?,
    val rawUrl: String?,
    val name: String?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long
) {
    companion object {
        const val BOOKMARK = "bookmark"
        const val FOLDER = "folder"
    }
}

@Dao
interface WaitingDeleteDao {
    /** The deletes that are meant for the cloud of [account]. */
    @Query("SELECT * FROM waiting_delete WHERE account IS NULL OR account = :account")
    suspend fun getWaiting(account: String): List<WaitingDelete>

    /**
     * Notes the delete of the bookmarks stored under [links], made at [now] while [account] was
     * signed in. It is later than their last change, also when the clock of the phone is behind.
     */
    @Query(
        """
        INSERT OR REPLACE INTO waiting_delete (kind, id, account, rawUrl, name, deleted_at)
        SELECT '${WaitingDelete.BOOKMARK}', id, COALESCE(cloud_of, :account),
            CASE WHEN COALESCE(cloud_of, :account) IS NULL THEN NULL ELSE rawUrl END, NULL,
            MAX(:now, COALESCE(changed_at, creation_date))
        FROM bookmark WHERE rawUrl IN (:links)
    """
    )
    suspend fun addBookmarks(links: List<String>, account: String?, now: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(delete: WaitingDelete)

    @Delete
    suspend fun remove(delete: WaitingDelete)

    @Query("DELETE FROM waiting_delete WHERE kind = :kind AND id IN (:ids)")
    suspend fun remove(kind: String, ids: List<Long>)
}

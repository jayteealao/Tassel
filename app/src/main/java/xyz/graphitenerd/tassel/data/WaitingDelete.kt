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
 * @property rawUrl The link of a deleted bookmark whose link this phone knows from a download: all
 * its documents go, as the cloud can hold one link in two. Null for any other, and then only the
 * document [id] goes, as another phone can have saved the link and nobody here has seen that
 * @property creationDate When the deleted bookmark was created. It says whether the document [id] still
 * holds that one: an older bookmark of the same link, from another phone, can have taken its place
 * @property name The name of a deleted folder, as another folder can have its id in the cloud
 * @property deletedAt When it was deleted: a change made later wins over the delete
 * @property sentAt When it was sent, for one that has to be sent once more because an upload that was
 * cut off could still arrive after it; null for one that the cloud has not had
 */
@Entity(tableName = "waiting_delete", primaryKeys = ["kind", "id"])
data class WaitingDelete(
    val kind: String,
    val id: Long,
    val account: String?,
    val rawUrl: String?,
    val name: String?,
    @ColumnInfo(name = "creation_date") val creationDate: Long?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long,
    @ColumnInfo(name = "sent_at") val sentAt: Long? = null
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
     * Notes the delete of the bookmarks of [account] stored under [links], made at [now]. It
     * is later than their last change or save, also when the clock of the phone is behind.
     *
     * Here alone is decided what a delete means in the cloud. It means the link, in every document,
     * when a download showed this phone that the cloud has the link. When this phone only sent the
     * bookmark itself, or never did, and always with [onlyTheseIds], it means that one document: the
     * copy that another phone saved stays, and comes to this phone at its next sign-in.
     */
    @Query(
        """
        INSERT OR REPLACE INTO waiting_delete (kind, id, account, rawUrl, name, creation_date, deleted_at)
        SELECT '${WaitingDelete.BOOKMARK}', id, :account,
            CASE WHEN link_downloaded AND cloud_of = :account AND NOT :onlyTheseIds THEN rawUrl END,
            NULL,
            creation_date,
            MAX(:now, COALESCE(changed_at, creation_date),
                COALESCE(saved_again_at, creation_date))
        FROM bookmark WHERE rawUrl IN (:links)
    """
    )
    suspend fun addBookmarks(
        links: List<String>,
        account: String?,
        now: Long,
        onlyTheseIds: Boolean
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(delete: WaitingDelete)

    /**
     * The cloud has had this delete, and it is sent once more later. Only the document [id] is meant
     * then: that is the one that an upload of this phone could bring back.
     */
    @Query(
        "UPDATE waiting_delete SET sent_at = :now, rawUrl = NULL WHERE kind = :kind AND id = :id"
    )
    suspend fun markSent(kind: String, id: Long, now: Long)

    @Delete
    suspend fun remove(delete: WaitingDelete)

    @Query("DELETE FROM waiting_delete WHERE kind = :kind AND id IN (:ids)")
    suspend fun remove(kind: String, ids: List<Long>)
}

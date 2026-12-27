package xyz.graphitenerd.tassel.data

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FIRST_RANDOM_FOLDER_ID
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID
import xyz.graphitenerd.tassel.model.newFolderId

@Dao
interface FolderDao {
    @Upsert
    suspend fun insertFolder(folder: BookmarkFolder)

    /** Inserts a new folder; a folder that has its id already is never replaced. */
    @Insert
    suspend fun insertNewFolder(folder: BookmarkFolder)

    /** The subfolders of [parentId] with their counts, again each time a folder or bookmark changes. */
    @Query(FOLDER_SUMMARIES)
    fun observeFolderSummaries(parentId: Long): Flow<List<FolderSummary>>

    /** Moves those of the folders [ids] that are elsewhere into [parentId]; the move waits to be sent. */
    @Query(
        "UPDATE bookmark_folder SET parentId = :parentId, synced = 0 " +
            "WHERE id IN (:ids) AND parentId IS NOT :parentId"
    )
    suspend fun moveFolders(ids: List<Long>, parentId: Long)

    /** Puts folder [id] back from [from] to [to], where it was with the mark [synced]. */
    @Query(
        "UPDATE bookmark_folder SET parentId = :to, synced = :synced " +
            "WHERE id = :id AND parentId = :from"
    )
    suspend fun moveBack(id: Long, from: Long, to: Long, synced: Boolean)

    /** The folders with no bookmark and no subfolder in them. */
    @Query(
        """
        SELECT id FROM bookmark_folder
        WHERE id NOT IN (SELECT folderId FROM bookmark WHERE folderId IS NOT NULL)
        AND id NOT IN (SELECT parentId FROM bookmark_folder WHERE parentId IS NOT NULL)
    """
    )
    suspend fun getEmptyFolderIds(): List<Long>

    /** The folders to send now: those whose parent the cloud has already. Home is never sent. */
    @Query(
        """
        SELECT f.* FROM bookmark_folder f LEFT JOIN bookmark_folder p ON p.id = f.parentId
        WHERE f.synced = 0 AND f.id != $HOME_FOLDER_ID
        AND (f.parentId IS NULL OR f.parentId = $HOME_FOLDER_ID OR p.cloud_of IS NOT NULL)
    """
    )
    suspend fun getWaitingFolders(): List<BookmarkFolder>

    /** The folders that would be lost with this phone, or whose place would. */
    @Query("SELECT id FROM bookmark_folder WHERE synced = 0 AND id != $HOME_FOLDER_ID")
    suspend fun getUnsentIds(): List<Long>

    /** Those of [getUnsentIds] made by an earlier version, which sent folders but kept no mark of it. */
    @Query(
        "SELECT id FROM bookmark_folder WHERE synced = 0 AND cloud_of IS NULL " +
            "AND id != $HOME_FOLDER_ID AND id < $FIRST_RANDOM_FOLDER_ID"
    )
    suspend fun getUnprovenIds(): List<Long>

    /** Leaves only Home. This is no delete, so nothing is noted for the cloud. */
    @Query("DELETE FROM bookmark_folder WHERE id != $HOME_FOLDER_ID")
    suspend fun removeAll()

    /** The cloud of [account] has folder [id] in [parentId]; one that moved meanwhile still waits. */
    @Query(
        "UPDATE bookmark_folder SET cloud_of = :account, synced = (parentId IS :parentId) " +
            "WHERE id = :id"
    )
    suspend fun markSent(id: Long, parentId: Long?, account: String)

    /** The cloud does not have the folders [ids]: they wait to be sent. */
    @Query("UPDATE bookmark_folder SET synced = 0, cloud_of = NULL WHERE id IN (:ids)")
    suspend fun markWaiting(ids: List<Long>)

    /**
     * Gives folder [old] a new id, with its subfolders and bookmarks, because another folder has its id
     * in the cloud. This is no change of the bookmarks, so they keep the time of their last one. They
     * wait to be sent; with [keepUnproven], one that only an earlier version marked as sent keeps
     * that mark, so that it still does not count as newer than its cloud copy.
     */
    @Transaction
    suspend fun renumber(old: Long, keepUnproven: Boolean): Long {
        val folder = getFolderById(old)
        val id = newFolderId()
        insertNewFolder(folder.copy(id = id, synced = false, cloudOf = null))
        moveFolders(getFolderChildren(old).map { it.id }, id)
        refileBookmarks(old, id, keepUnproven)
        deleteFolder(folder)
        return id
    }

    @Query(
        "UPDATE bookmark SET folderId = :to, open_waits = 1, synced = (:keepUnproven " +
            "AND synced AND cloud_of IS NULL AND changed_at IS NULL) WHERE folderId = :from"
    )
    suspend fun refileBookmarks(from: Long, to: Long, keepUnproven: Boolean)

    @Delete
    suspend fun deleteFolder(folder: BookmarkFolder)

    @Query("SELECT * FROM bookmark_folder")
    suspend fun getFolders(): List<BookmarkFolder>

    @Query("SELECT * FROM bookmark_folder WHERE parentId = :id")
    suspend fun getFolderChildren(id: Long?): List<BookmarkFolder>

    @Query("SELECT * FROM bookmark_folder WHERE id = :id")
    suspend fun getFolderById(id: Long): BookmarkFolder

    /** Folder [id], again each time it changes; null once it is deleted. */
    @Query("SELECT * FROM bookmark_folder WHERE id = :id")
    fun observeFolder(id: Long): Flow<BookmarkFolder?>

    private companion object {
        const val FOLDER_SUMMARIES =
            "SELECT f.id, f.name, f.parentId, " +
                "(SELECT COUNT(*) FROM bookmark b WHERE b.folderId = f.id) AS bookmarkCount, " +
                "(SELECT COUNT(*) FROM bookmark_folder c WHERE c.parentId = f.id) AS folderCount " +
                "FROM bookmark_folder f WHERE f.parentId = :parentId ORDER BY f.name COLLATE NOCASE"
    }
}

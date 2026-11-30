package xyz.graphitenerd.tassel.data

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary

@Dao
interface FolderDao {
    @Upsert
    suspend fun insertFolder(folder: BookmarkFolder)

    /** Inserts a new folder and returns the id that the database gave it. */
    @Insert
    suspend fun insertNewFolder(folder: BookmarkFolder): Long

    @Query(FOLDER_SUMMARIES)
    suspend fun getFolderSummaries(parentId: Long): List<FolderSummary>

    /** The subfolders of [parentId] with their counts, again each time a folder or bookmark changes. */
    @Query(FOLDER_SUMMARIES)
    fun observeFolderSummaries(parentId: Long): Flow<List<FolderSummary>>

    @Upsert
    suspend fun updateFolders(folders: List<BookmarkFolder>)

    @Delete
    suspend fun deleteFolder(folder: BookmarkFolder)

    @Query("SELECT * FROM bookmark_folder")
    suspend fun getFolders(): List<BookmarkFolder>

    @Query("SELECT * FROM bookmark_folder WHERE parentId = :id")
    suspend fun getFolderChildren(id: Long?): List<BookmarkFolder>

    /** The subfolders of [parentId] sorted by name, again each time a folder changes. */
    @Query("SELECT * FROM bookmark_folder WHERE parentId = :parentId ORDER BY name COLLATE NOCASE")
    fun observeChildFolders(parentId: Long): Flow<List<BookmarkFolder>>

    @Query("SELECT * FROM bookmark_folder WHERE name = :name")
    suspend fun getFolderByName(name: String): BookmarkFolder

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

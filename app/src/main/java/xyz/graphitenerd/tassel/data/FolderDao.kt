package xyz.graphitenerd.tassel.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary

@Dao
interface FolderDao {
    @Upsert
    fun insertFolder(folder: BookmarkFolder)

    /** Inserts a new folder and returns the id that the database gave it. */
    @Insert
    fun insertNewFolder(folder: BookmarkFolder): Long

    @Query(
        "SELECT f.id, f.name, f.parentId, " +
            "(SELECT COUNT(*) FROM bookmark b WHERE b.folderId = f.id) AS bookmarkCount, " +
            "(SELECT COUNT(*) FROM bookmark_folder c WHERE c.parentId = f.id) AS folderCount " +
            "FROM bookmark_folder f WHERE f.parentId = :parentId ORDER BY f.name COLLATE NOCASE"
    )
    fun getFolderSummaries(parentId: Long): List<FolderSummary>

    @Upsert
    fun updateFolders(folders: List<BookmarkFolder>)

    @Delete
    fun deleteFolder(folder: BookmarkFolder)

    @Query("SELECT * FROM bookmark_folder")
    fun getFolders(): List<BookmarkFolder>

    @Query("SELECT * FROM bookmark_folder WHERE parentId = :id")
    fun getFolderChildren(id: Long?): List<BookmarkFolder>

    @Query("SELECT * FROM bookmark_folder WHERE name = :name")
    fun getFolderByName(name: String): BookmarkFolder

    @Query("SELECT * FROM bookmark_folder WHERE id = :id")
    fun getFolderById(id: Long): BookmarkFolder

    @Query(
        "SELECT folder.id AS id, folder.name AS name, " +
            "child_folder.parentId AS parentFolderId, " +
            "bookmark.id AS bookmarkId, bookmark.url AS Url " +
            "FROM bookmark_folder AS folder, bookmark_folder as child_folder, bookmark " +
            "WHERE folder.id = child_folder.id AND folder.id = bookmark.folderId"
    )
    fun getFoldersAndBookmarks(): Map<BookmarkFolder, List<folderWithContents>>

    @Query(
        "SELECT * FROM bookmark_folder " +
            "JOIN bookmark ON bookmark_folder.id = bookmark.folderId"
    )
    fun getFoldersAndBookmarksB(): Map<BookmarkFolder, List<Bookmark>>

//    fun foldersPagingSource(): PagingSource<Int, BookmarkFolder>

    data class folderWithContents(
        val id: Long,
        val name: String,
        val parentFolderId: Long,
        val Url: String
    )
}

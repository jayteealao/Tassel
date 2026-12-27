package xyz.graphitenerd.tassel.data.repository

import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary

interface IFolderRepository {
    suspend fun getFolderById(id: Long): BookmarkFolder
    suspend fun getFoldersByParentId(id: Long?): List<BookmarkFolder>

    /** Stores [folder] under its own id, as the undo of its delete does. */
    suspend fun insertFolder(folder: BookmarkFolder)

    /** Moves the folders [ids] into [parentId], here and in the signed-in account. */
    suspend fun moveFolders(ids: List<Long>, parentId: Long)
    suspend fun getFolders(): List<BookmarkFolder>
    suspend fun deleteFolderById(folderId: Long)

    /** Creates a folder named [name] in [parentId], sends it to the cloud under its new id, and returns it. */
    suspend fun createFolder(name: String, parentId: Long): BookmarkFolder

    /** Folder [id], again on each change; null once it is deleted. */
    fun observeFolder(id: Long): Flow<BookmarkFolder?>

    /**
     * The subfolders of [parentId], each with its bookmark and subfolder counts, sorted by name;
     * again each time a folder or bookmark changes.
     */
    fun observeFolderSummaries(parentId: Long): Flow<List<FolderSummary>>
}

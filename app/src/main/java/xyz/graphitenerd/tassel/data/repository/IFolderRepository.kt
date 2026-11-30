package xyz.graphitenerd.tassel.data.repository

import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary

interface IFolderRepository {
    suspend fun getFolderById(id: Long): BookmarkFolder
    suspend fun getFoldersByParentId(id: Long?): List<BookmarkFolder>
    suspend fun getFolderByName(name: String): BookmarkFolder
    suspend fun insertFolder(folder: BookmarkFolder)
    suspend fun updateFolders(folders: List<BookmarkFolder>)
    suspend fun deleteFolder(folder: BookmarkFolder)
    suspend fun getFolders(): List<BookmarkFolder>
    fun syncFoldersToCloud()
    fun syncFoldersFromCloud(onComplete: () -> Unit = {})

    suspend fun saveAndSyncFolder(folder: BookmarkFolder)
    suspend fun deleteFolderById(folderId: Long)

    /** The subfolders of [parentId], each with its bookmark and subfolder counts, sorted by name. */
    suspend fun getFolderSummaries(parentId: Long): List<FolderSummary>

    /** Creates a folder named [name] in [parentId], saves it to the cloud under its new id, and returns it. */
    suspend fun createFolder(name: String, parentId: Long): BookmarkFolder

    /** Folder [id], again on each change; null once it is deleted. */
    fun observeFolder(id: Long): Flow<BookmarkFolder?>

    /** The subfolders of [parentId] sorted by name, again on each change. */
    fun observeChildFolders(parentId: Long): Flow<List<BookmarkFolder>>

    /** [getFolderSummaries], again each time a folder or bookmark changes. */
    fun observeFolderSummaries(parentId: Long): Flow<List<FolderSummary>>
}

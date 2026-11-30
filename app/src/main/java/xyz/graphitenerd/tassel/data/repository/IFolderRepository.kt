package xyz.graphitenerd.tassel.data.repository

import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary

interface IFolderRepository {
    fun getFolderById(id: Long): BookmarkFolder
    fun getFoldersByParentId(id: Long?): List<BookmarkFolder>
    fun getFolderByName(name: String): BookmarkFolder
    fun insertFolder(folder: BookmarkFolder)
    fun updateFolders(folders: List<BookmarkFolder>)
    fun deleteFolder(folder: BookmarkFolder)
    fun getFolders(): List<BookmarkFolder>
    fun syncFoldersToCloud()
    fun syncFoldersFromCloud(onComplete: () -> Unit = {})

    suspend fun saveAndSyncFolder(folder: BookmarkFolder)
    suspend fun deleteFolderById(folderId: Long)

    /** The subfolders of [parentId], each with its bookmark and subfolder counts, sorted by name. */
    fun getFolderSummaries(parentId: Long): List<FolderSummary>

    /** Creates a folder named [name] in [parentId], saves it to the cloud under its new id, and returns it. */
    suspend fun createFolder(name: String, parentId: Long): BookmarkFolder
}

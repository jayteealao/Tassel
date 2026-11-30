package xyz.graphitenerd.tassel.data.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.FolderDao
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.StorageService

@Singleton
class FolderRepository @Inject constructor(
    private val folderDao: FolderDao,
    private val storageService: StorageService,
    private val accountService: AccountService,
    private val scope: CoroutineScope
) : IFolderRepository {

    init {
        if (accountService.hasUser() and !storageService.isUserSet()) {
            storageService.setUserId(accountService.getUserId())
        }
    }

    override fun getFolderById(id: Long) = folderDao.getFolderById(id)

    override fun getFoldersByParentId(id: Long?) = folderDao.getFolderChildren(id)

    override fun getFolderByName(name: String) = folderDao.getFolderByName(name)

    override fun insertFolder(folder: BookmarkFolder) = folderDao.insertFolder(folder)

    override fun updateFolders(folders: List<BookmarkFolder>) = folderDao.updateFolders(folders)

    override fun deleteFolder(folder: BookmarkFolder) = folderDao.deleteFolder(folder)

    override fun getFolders() = folderDao.getFolders()

    override fun syncFoldersToCloud() {
        if (!accountService.hasUser()) return
        scope.launch(Dispatchers.IO) {
            val folders = getFolders()
            storageService.syncFoldersToCloud(folders)
        }
    }

    override fun syncFoldersFromCloud(onComplete: () -> Unit) {
        if (!accountService.hasUser()) {
            onComplete()
            return
        }

        if (!storageService.isUserSet()) {
            storageService.setUserId(accountService.getUserId())
        }

        storageService.syncFoldersFromFirebase(
            onError = { onComplete() },
            onResult = { folders ->
                scope.launch(Dispatchers.IO) {
                    folders.forEach { folder ->
                        folderDao.insertFolder(folder)
                    }
                    onComplete()
                }
            }
        )
    }

    override suspend fun saveAndSyncFolder(folder: BookmarkFolder) {
        insertFolder(folder)
        saveToCloud(folder)
    }

    override suspend fun deleteFolderById(folderId: Long) {
        val folder = folderDao.getFolderById(folderId)
        folderDao.deleteFolder(folder)
    }

    override fun getFolderSummaries(parentId: Long): List<FolderSummary> =
        folderDao.getFolderSummaries(parentId)

    override suspend fun createFolder(name: String, parentId: Long): BookmarkFolder {
        val folder = BookmarkFolder(name = name, parentId = parentId)
        val created = folder.copy(id = folderDao.insertNewFolder(folder))
        saveToCloud(created)
        return created
    }

    /** Copies [folder] to the signed-in account; without an account the folder stays on the device. */
    private suspend fun saveToCloud(folder: BookmarkFolder) {
        if (!accountService.hasUser()) return
        if (!storageService.isUserSet()) storageService.setUserId(accountService.getUserId())
        storageService.saveFolder(folder)
    }
}

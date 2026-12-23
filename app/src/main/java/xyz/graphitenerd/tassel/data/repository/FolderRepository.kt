package xyz.graphitenerd.tassel.data.repository

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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

    override suspend fun getFolderById(id: Long) = folderDao.getFolderById(id)

    override suspend fun getFoldersByParentId(id: Long?) = folderDao.getFolderChildren(id)

    override suspend fun insertFolder(folder: BookmarkFolder) = folderDao.insertFolder(folder)

    /** Updates [folders] here and in the signed-in account, so a moved folder stays moved. */
    override suspend fun updateFolders(folders: List<BookmarkFolder>) {
        folderDao.updateFolders(folders)
        folders.forEach { saveToCloud(it) }
    }

    override suspend fun deleteFolder(folder: BookmarkFolder) = folderDao.deleteFolder(folder)

    override suspend fun getFolders() = folderDao.getFolders()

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
                    // Parents before their subfolders, and one bad row skips only that folder.
                    var pending = folders
                    while (pending.isNotEmpty()) {
                        val failed = pending.filterNot { folder ->
                            try {
                                folderDao.insertFolder(folder)
                                true
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                false
                            }
                        }
                        if (failed.size == pending.size) {
                            Log.w(SYNC_TAG, "Skipped ${failed.size} cloud folders that could not be stored")
                            break
                        }
                        pending = failed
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

    override suspend fun getFolderSummaries(parentId: Long): List<FolderSummary> =
        folderDao.getFolderSummaries(parentId)

    override fun observeFolder(id: Long): Flow<BookmarkFolder?> = folderDao.observeFolder(id)

    override fun observeChildFolders(parentId: Long): Flow<List<BookmarkFolder>> =
        folderDao.observeChildFolders(parentId)

    override fun observeFolderSummaries(parentId: Long): Flow<List<FolderSummary>> =
        folderDao.observeFolderSummaries(parentId)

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

/** The log tag of the cloud sync. */
internal const val SYNC_TAG = "TasselSync"

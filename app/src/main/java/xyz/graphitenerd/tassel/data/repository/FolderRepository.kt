package xyz.graphitenerd.tassel.data.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import xyz.graphitenerd.tassel.data.FolderDao
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.model.newFolderId

@Singleton
class FolderRepository @Inject constructor(
    private val folderDao: FolderDao,
    private val cloud: CloudSync
) : IFolderRepository {

    override suspend fun getFolderById(id: Long) = folderDao.getFolderById(id)

    override suspend fun getFoldersByParentId(id: Long?) = folderDao.getFolderChildren(id)

    override suspend fun insertFolder(folder: BookmarkFolder) {
        folderDao.insertFolder(folder)
        cloud.send()
    }

    override suspend fun moveFolders(ids: List<Long>, parentId: Long) {
        folderDao.moveFolders(ids, parentId)
        cloud.send()
    }

    override suspend fun getFolders() = folderDao.getFolders()

    override suspend fun deleteFolderById(folderId: Long) {
        val folder = folderDao.getFolderById(folderId)
        folderDao.deleteFolder(folder)
    }

    override fun observeFolder(id: Long): Flow<BookmarkFolder?> = folderDao.observeFolder(id)

    override fun observeFolderSummaries(parentId: Long): Flow<List<FolderSummary>> =
        folderDao.observeFolderSummaries(parentId)

    override suspend fun createFolder(name: String, parentId: Long): BookmarkFolder {
        val folder = BookmarkFolder(id = newFolderId(), name = name, parentId = parentId)
        folderDao.insertNewFolder(folder)
        cloud.send()
        return folder
    }
}

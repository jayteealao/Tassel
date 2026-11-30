package xyz.graphitenerd.tassel.model

/** One folder row as a list shows it: the folder and how many bookmarks and subfolders it holds. */
data class FolderSummary(
    val id: Long,
    val name: String,
    val parentId: Long?,
    val bookmarkCount: Int,
    val folderCount: Int,
)

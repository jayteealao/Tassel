package xyz.graphitenerd.tassel.ui

/** A folder as the Add Bookmark form names it: its [folderName] and [folderId]. */
data class FileTree(
    val folderName: String = "home",
    val folderId: Long = 1,
    val parent: FileTree? = null,
    val children: List<FileTree> = listOf()
) {

    fun withChildren(childrenProvider: (FileTree) -> List<FileTree>): FileTree {
        val newChildren = childrenProvider(this)
        return copy(children = newChildren.map { it.copy(parent = this) })
    }
}

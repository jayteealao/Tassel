package xyz.graphitenerd.tassel.navigation

import androidx.navigation3.runtime.NavKey

/**
 * Goes to folder [targetId] of [path] (the folder ids from Home down to the folder on screen) by
 * editing the folder entries at the top of this back stack, the same entries system back pops.
 *
 * When one of those entries is [targetId], every entry above it is removed, which is what system
 * back does one step at a time; so Up from a folder equals one back. When none is (the stack and
 * the path disagree, say after sync moved the folder), the folder entries are replaced by one entry
 * per folder of [path] down to [targetId]. Entries below the folder entries, such as Recents, are
 * never touched, and a stack with no folder entry is left as it is.
 */
fun MutableList<NavKey>.popToFolder(path: List<Long>, targetId: Long) {
    var start = size
    while (start > 0 && this[start - 1] is TasselRoute.Folders) start--
    if (start == size) return

    val match = (size - 1 downTo start).firstOrNull {
        (this[it] as TasselRoute.Folders).folderId == targetId
    }
    if (match != null) {
        while (size > match + 1) removeAt(lastIndex)
        return
    }

    val depth = path.indexOf(targetId)
    if (depth < 0) return
    while (size > start) removeAt(lastIndex)
    path.take(depth + 1).forEach { add(TasselRoute.Folders(it)) }
}

/**
 * Shows folder [folderId] in the detail pane beside the folder list of a wide window.
 *
 * When the top two entries are folder levels (the list and the detail), the detail is replaced, so
 * picking a sibling folder in the list does not stack up levels; it is left as it is when it already
 * shows [folderId]. Otherwise (Home alone) the folder is pushed, and becomes the detail.
 */
fun MutableList<NavKey>.showFolderBeside(folderId: Long) {
    val top = lastOrNull()
    val below = getOrNull(size - 2)
    if (top is TasselRoute.Folders && below is TasselRoute.Folders) {
        if (top.folderId != folderId) this[lastIndex] = TasselRoute.Folders(folderId)
    } else {
        add(TasselRoute.Folders(folderId))
    }
}

/**
 * Takes [gone], the entry of a folder that no longer exists, off this back stack in favour of
 * [fallbackId], its parent or Home. When the entry under it already shows [fallbackId], the entry
 * is popped, as back would; otherwise it is replaced, so the stack, the pane metadata and the
 * folder on screen name the same folder. A stack without [gone] is left as it is.
 */
fun MutableList<NavKey>.replaceGoneFolder(gone: TasselRoute.Folders, fallbackId: Long) {
    val index = lastIndexOf(gone)
    if (index < 0) return
    val below = getOrNull(index - 1)
    if (below is TasselRoute.Folders && below.folderId == fallbackId) {
        removeAt(index)
    } else {
        this[index] = TasselRoute.Folders(fallbackId)
    }
}

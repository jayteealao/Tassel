package xyz.graphitenerd.tassel.ui.foldersheet

import kotlinx.coroutines.CancellationException
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.FolderSummary
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

/** The deepest folder path that is walked; a deeper chain (or a loop) stops here. */
private const val MAX_FOLDER_DEPTH = 64

/** The crumb of the root folder. */
val HOME_CRUMB = FolderCrumb(HOME_FOLDER_ID, FolderSheetCopy.HOME)

/** The rows of [summaries] as the folder sheet and the Folders screen show them, without [excluded]. */
fun folderRows(
    summaries: List<FolderSummary>,
    excluded: Set<Long> = emptySet()
): List<FolderRowUi> = summaries
    .filterNot { it.id in excluded }
    .map { summary ->
        FolderRowUi(
            id = summary.id,
            label = FolderSheetCopy.displayName(summary.id, summary.name),
            untitled = FolderSheetCopy.isUntitled(summary.id, summary.name),
            countLine = FolderSheetCopy.countLine(summary.bookmarkCount, summary.folderCount),
            hasSubfolders = summary.folderCount > 0
        )
    }

/** The crumbs from Home down to [folderId], or null when that folder (or one above it) does not exist. */
suspend fun folderPath(folders: IFolderRepository, folderId: Long): List<FolderCrumb>? {
    val crumbs = ArrayDeque<FolderCrumb>()
    var id: Long? = folderId
    while (id != null && crumbs.size < MAX_FOLDER_DEPTH) {
        val folder = try {
            folders.getFolderById(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        crumbs.addFirst(FolderCrumb(folder.id, FolderSheetCopy.displayName(folder.id, folder.name)))
        id = folder.parentId
    }
    return crumbs.toList()
}

/** What the folder sheet is for. One sheet serves all three jobs; the mode sets its words. */
sealed interface FolderSheetMode {
    /**
     * Moving [count] selected items, [excludedFolderIds] of them folders; [fromLabel] names where
     * they come from.
     */
    data class Move(
        val count: Int,
        val fromLabel: String,
        val excludedFolderIds: Set<Long> = emptySet()
    ) : FolderSheetMode {
        /** "1 bookmark", "2 folders", or "3 items" when both are moving. */
        val what: String get() = FolderSheetCopy.items(
            bookmarks = count - excludedFolderIds.size,
            folders = excludedFolderIds.size
        )
    }

    /** Choosing where a new bookmark is saved; [nowLabel] names the folder chosen so far. */
    data class Choose(val nowLabel: String) : FolderSheetMode

    /** Naming a new folder. [standalone] is true when the sheet was opened only to create one. */
    data class Create(val standalone: Boolean) : FolderSheetMode
}

/** One level of the path the sheet shows. */
data class FolderCrumb(val id: Long, val label: String)

/** One folder row of the sheet. */
data class FolderRowUi(
    val id: Long,
    val label: String,
    val untitled: Boolean,
    val countLine: String,
    val hasSubfolders: Boolean
)

/** The name field of create mode. */
data class CreateForm(val name: String = "", val error: String? = null, val saving: Boolean = false)

enum class SheetError { MoveFailed, LoadFailed }

/** Everything the folder sheet draws. It holds no callbacks, so its owner can move without the sheet changing. */
data class FolderSheetUiState(
    val visible: Boolean = false,
    val mode: FolderSheetMode? = null,
    val returnMode: FolderSheetMode? = null,
    val folderId: Long = HOME_FOLDER_ID,
    val path: List<FolderCrumb> = listOf(FolderCrumb(HOME_FOLDER_ID, FolderSheetCopy.HOME)),
    val rows: List<FolderRowUi> = emptyList(),
    val loading: Boolean = false,
    val pickedId: Long? = null,
    val create: CreateForm? = null,
    val error: SheetError? = null
) {
    /** The folder the sheet shows now. */
    val here: FolderCrumb get() = path.lastOrNull() ?: FolderCrumb(folderId, FolderSheetCopy.HOME)

    /**
     * The folder that confirm acts on: the picked row, or the sheet's own folder when its crumb is
     * picked; else the sheet's own folder when it has no subfolders to pick from (or they could
     * not load); else none, and confirm is disabled.
     */
    val confirmTarget: FolderCrumb?
        get() {
            rows.firstOrNull { it.id == pickedId }?.let { return FolderCrumb(it.id, it.label) }
            if (pickedId != null && pickedId == here.id) return here
            if (loading) return null
            return if (rows.isEmpty() || error == SheetError.LoadFailed) here else null
        }
}

/** The words of the folder sheet. */
object FolderSheetCopy {
    const val HOME = "Home"
    const val UNTITLED = "Untitled folder"
    const val NEW_FOLDER = "New folder"
    const val NEW_FOLDER_HERE = "New folder here"
    const val CREATE_FOLDER = "Create folder"
    const val CREATING = "Creating…"
    const val PICK_A_FOLDER = "Pick a folder"
    const val CANCEL = "Cancel"
    const val CLOSE = "Close"
    const val TRY_AGAIN = "Try again"
    const val NAME = "Name"
    const val NAME_REQUIRED = "Name the folder."
    const val CURRENT_LOCATION = "Current location"
    const val SAVE_IN = "Save in"
    const val MOVE_FAILED_BODY = "Nothing was moved. Your bookmarks are safe on this phone. Try again."
    const val LOAD_FAILED_TITLE = "Couldn’t load your folders"

    /** A folder with no real name: blank, or the "undefined" an old version of the app wrote. */
    fun isUntitled(id: Long, name: String?): Boolean = id != HOME_FOLDER_ID &&
        (name.isNullOrBlank() || name.trim().equals("undefined", ignoreCase = true))

    /** The name a person sees for a folder: Home for the root, "Untitled folder" for one with no name. */
    fun displayName(id: Long, name: String?): String = when {
        id == HOME_FOLDER_ID -> HOME
        isUntitled(id, name) -> UNTITLED
        else -> name.orEmpty().trim()
    }

    /** "16 bookmarks · 19 folders", "1 bookmark", "2 folders", or "Empty". */
    fun countLine(bookmarks: Int, folders: Int): String {
        val parts = buildList {
            if (bookmarks > 0) add(plural(bookmarks, "bookmark"))
            if (folders > 0) add(plural(folders, "folder"))
        }
        return if (parts.isEmpty()) "Empty" else parts.joinToString(" · ")
    }

    fun pathText(path: List<FolderCrumb>): String = path.joinToString(" / ") { it.label }

    fun title(mode: FolderSheetMode?): String = when (mode) {
        is FolderSheetMode.Move -> "Move ${mode.what}"
        is FolderSheetMode.Choose -> SAVE_IN
        is FolderSheetMode.Create, null -> NEW_FOLDER
    }

    fun subtitle(mode: FolderSheetMode?, path: List<FolderCrumb>): String = when (mode) {
        is FolderSheetMode.Move -> "From ${mode.fromLabel}"
        is FolderSheetMode.Choose -> "Now: ${mode.nowLabel}"
        is FolderSheetMode.Create, null -> createIn(path)
    }

    fun createIn(path: List<FolderCrumb>): String = "Create in: ${pathText(path)}"

    /** The label of the primary button for [state]. */
    fun confirmLabel(state: FolderSheetUiState): String {
        state.create?.let { return if (it.saving) CREATING else CREATE_FOLDER }
        val target = state.confirmTarget ?: return PICK_A_FOLDER
        return when (state.mode) {
            is FolderSheetMode.Choose -> "Save in ${target.label}"
            else -> "Move to ${target.label}"
        }
    }

    fun openFolder(label: String): String = "Open $label"

    fun emptyTitle(state: FolderSheetUiState): String =
        if (state.mode is FolderSheetMode.Choose && state.folderId == HOME_FOLDER_ID) {
            "No folders yet"
        } else {
            "No folders in ${state.here.label}"
        }

    fun emptyBody(state: FolderSheetUiState): String {
        val here = state.here.label
        return when (state.mode) {
            is FolderSheetMode.Choose ->
                if (state.folderId == HOME_FOLDER_ID) {
                    "Bookmarks save to Home until you make a folder."
                } else {
                    "Save the bookmark in $here itself, or make a folder in it."
                }

            else -> "Move the bookmarks into $here itself, or make a folder in it."
        }
    }

    fun moveFailedTitle(what: String): String = "Couldn’t move $what"

    fun loadFailedBody(state: FolderSheetUiState): String = when (state.mode) {
        is FolderSheetMode.Move ->
            "Your bookmarks stay where they are, safe on this phone. Try again."

        else -> "Your bookmark will save to ${state.here.label}. You can move it later."
    }

    /** "Programming already has a folder named Rust. Pick another name." */
    fun duplicateName(parentLabel: String, name: String): String =
        "$parentLabel already has a folder named ${quoteIfNeeded(name)}. Pick another name."

    /** "Save in: Work", the spoken name of Add Bookmark's folder field. */
    fun saveInSpoken(label: String): String = "$SAVE_IN: $label"

    const val UNDO = "Undo"
    const val OPEN = "Open"
    const val LOAD_FAILED_BODY = "Your bookmarks on this phone are safe."
    const val FOLDER_PATH = "Folder path"
    const val LOADING = "Loading"

    /** "Moved 3 bookmarks to Rust", "Moved 2 folders to Rust", or "Moved 4 items to Rust" when mixed. */
    fun moved(bookmarks: Int, folders: Int, targetLabel: String): String =
        "Moved ${items(bookmarks, folders)} to $targetLabel"

    /** "3 bookmarks", "2 folders", or "4 items" when both. */
    fun items(bookmarks: Int, folders: Int): String = when {
        folders == 0 -> plural(bookmarks, "bookmark")
        bookmarks == 0 -> plural(folders, "folder")
        else -> plural(bookmarks + folders, "item")
    }

    /** The snackbar words of [record]. */
    fun moved(record: MoveRecord): String =
        moved(record.bookmarkCount, record.folderCount, record.targetLabel)

    /** "1 bookmark went to Home: its folder is gone." after an undo whose folder was deleted. */
    fun undoFellBack(count: Int): String = if (count == 1) {
        "1 bookmark went to Home: its folder is gone."
    } else {
        "$count bookmarks went to Home: their folder is gone."
    }

    /** "Back to Rust", the spoken name of Up in a nested folder. */
    fun backTo(label: String): String = "Back to $label"

    /** "Bookmarks in Home · 564", or "Bookmarks in Home" while the count is not known. */
    fun bookmarksIn(label: String, count: Int? = null): String =
        if (count == null) "Bookmarks in $label" else "Bookmarks in $label · $count"

    /** "New folder in Reading", the spoken name of the Folders bar's create action. */
    fun newFolderIn(label: String): String = "New folder in $label"

    /** The title of an empty folder on the Folders screen. */
    fun foldersEmptyTitle(here: FolderCrumb): String =
        if (here.id == HOME_FOLDER_ID) "Nothing filed yet" else "Nothing in ${here.label} yet"

    /** The body of an empty folder on the Folders screen. */
    fun foldersEmptyBody(here: FolderCrumb): String = if (here.id == HOME_FOLDER_ID) {
        "Make a folder for a topic, then move bookmarks in from Recents. Folders can hold folders."
    } else {
        "Save a bookmark here, or make a folder inside it."
    }

    private fun quoteIfNeeded(name: String): String =
        if (name.all { it.isLetterOrDigit() }) name else "“$name”"

    private fun plural(count: Int, noun: String): String = if (count ==
        1
    ) {
        "1 $noun"
    } else {
        "$count ${noun}s"
    }
}

/** What the person does inside the folder sheet, apart from confirming, which each screen owns. */
data class FolderSheetEvents(
    val onDismiss: () -> Unit = {},
    val onBrowse: (Long) -> Unit = {},
    val onPick: (Long) -> Unit = {},
    val onStartCreate: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onSubmitCreate: () -> Unit = {},
    val onCancelCreate: () -> Unit = {}
)

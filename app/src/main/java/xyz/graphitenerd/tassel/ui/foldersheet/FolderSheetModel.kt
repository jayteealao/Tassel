package xyz.graphitenerd.tassel.ui.foldersheet

/** The id of the root folder, which every screen calls Home. */
const val HOME_FOLDER_ID = 1L

/** What the folder sheet is for. One sheet serves all three jobs; the mode sets its words. */
sealed interface FolderSheetMode {
    /** Moving [count] selected items; [fromLabel] names where they come from, [excludedFolderIds] are the folders being moved. */
    data class Move(
        val count: Int,
        val fromLabel: String,
        val excludedFolderIds: Set<Long> = emptySet()
    ) : FolderSheetMode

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
     * The folder that confirm acts on: the picked row; else the sheet's own folder when it has
     * no subfolders to pick from (or they could not load); else none, and confirm is disabled.
     */
    val confirmTarget: FolderCrumb?
        get() {
            rows.firstOrNull { it.id == pickedId }?.let { return FolderCrumb(it.id, it.label) }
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
    const val MOVE_FAILED_BODY = "Nothing was moved. Check your connection, then try again."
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
        is FolderSheetMode.Move -> "Move ${plural(mode.count, "bookmark")}"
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

    fun moveFailedTitle(count: Int): String = "Couldn’t move ${plural(count, "bookmark")}"

    fun loadFailedBody(state: FolderSheetUiState): String = when (state.mode) {
        is FolderSheetMode.Move ->
            "Your bookmarks stay where they are. Check your connection, then try again."

        else -> "Your bookmark will save to ${state.here.label}. You can move it later."
    }

    /** "Programming already has a folder named Rust. Pick another name." */
    fun duplicateName(parentLabel: String, name: String): String =
        "$parentLabel already has a folder named ${quoteIfNeeded(name)}. Pick another name."

    /** "Save in: Work", the spoken name of Add Bookmark's folder field. */
    fun saveInSpoken(label: String): String = "$SAVE_IN: $label"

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

package xyz.graphitenerd.tassel.screens.share

import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy

/** Where the save of a shared link stands. */
enum class SharePhase {
    /** The shared text is being read; nothing is drawn yet. */
    Starting,

    /** The link is stored. */
    Saved,

    /** The shared text held no web link, so nothing was stored. */
    NoLink,

    /** The link could not be stored. */
    SaveFailed
}

/** Where the preview of a saved link stands. */
enum class PreviewPhase { Loading, Ready, Unavailable }

/** What the share card shows. Data only: the callbacks reach the card as parameters. */
data class ShareUiState(
    val phase: SharePhase = SharePhase.Starting,
    /** The link that was found and saved, in full. */
    val link: String = "",
    /** What the other app shared, quoted when it held no link. */
    val sharedText: String = "",
    /** The name of the folder the link is saved in. */
    val folderLabel: String = FolderSheetCopy.HOME,
    val preview: PreviewPhase = PreviewPhase.Loading,
    /** The page title once the preview is in, or the title the stored bookmark already had. */
    val title: String? = null,
    /** The site of the link, without `www.`. */
    val host: String = "",
    /** True once the sheet should go away: closed, undone or left. */
    val closed: Boolean = false
)

/**
 * True when the card has nothing more to load: the link is saved with its preview in or given
 * up, no link was found, or the save failed. The idle pause runs only then.
 */
val ShareUiState.settled: Boolean
    get() = when (phase) {
        SharePhase.Starting -> false
        SharePhase.Saved -> preview != PreviewPhase.Loading
        SharePhase.NoLink, SharePhase.SaveFailed -> true
    }

/** The words of the share card. */
object ShareCopy {
    fun savedTo(label: String): String = "Saved to $label"

    const val PREVIEW_UNAVAILABLE = "Preview unavailable"
    const val NOT_SAVED = "Not saved"
    const val NO_LINK = "No link found in what was shared."
    const val SAVE_FAILED = "Tassel couldn’t save this link."
    const val CHANGE_FOLDER = "Change folder"
    const val UNDO = "Undo"
    const val CLOSE = "Close"
    const val TRY_AGAIN = "Try again"
    const val LOADING_PREVIEW = "Loading preview"

    /** The title of the card's pane, read when it appears. */
    const val SHARE_DIALOG = "Saved link"

    /** The shared text quoted on the no-link card, cut at [SHARED_TEXT_PREVIEW] characters. */
    fun sharedText(text: String): String {
        val cut = if (text.length > SHARED_TEXT_PREVIEW) "…" else ""
        return "Shared text: “${text.take(SHARED_TEXT_PREVIEW)}$cut”"
    }
}

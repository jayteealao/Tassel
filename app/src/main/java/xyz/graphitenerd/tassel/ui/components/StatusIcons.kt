package xyz.graphitenerd.tassel.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.ui.graphics.vector.ImageVector

/** The glyphs of a status line and its folder action, from the one icon set of the app. */
object StatusIcons {
    /** Something was done: a save went through. */
    val Done: ImageVector get() = Icons.Filled.Check

    /** Something could not be done. */
    val Failed: ImageVector get() = Icons.Filled.ErrorOutline

    /** A folder, as on Change folder. */
    val Folder: ImageVector get() = Icons.Filled.Folder
}

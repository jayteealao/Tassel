package xyz.graphitenerd.tassel.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * A smart collection: the bookmarks that one rule picks. Its [title] is in sentence case, as every
 * screen shows it; [countLabel] heads the list while the count loads, [countLine] once it is known;
 * [emptyTitle] and [emptyBody] say why the list is empty. The [id] is stored in saved routes, so it
 * never changes.
 */
sealed class SmartCollection(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val countLabel: String,
    private val countSuffix: String,
    val emptyTitle: String,
    val emptyBody: String
) {
    /** The section label of the list, as "12 saved in the last 7 days". */
    open fun countLine(count: Int): String = "$count $countSuffix"

    /**
     * Bookmarks marked as unread (isRead = false)
     */
    data object ReadLater : SmartCollection(
        id = "read_later",
        title = "Read later",
        icon = Icons.Default.AutoStories,
        countLabel = "Not read yet",
        countSuffix = "not read yet",
        emptyTitle = "Nothing to read later",
        emptyBody = "Bookmarks you haven’t opened collect here."
    )

    /**
     * Bookmarks added in the last 7 days
     */
    data object RecentlyAdded : SmartCollection(
        id = "recently_added",
        title = "This week",
        icon = Icons.Default.CalendarToday,
        countLabel = "Saved in the last 7 days",
        countSuffix = "saved in the last 7 days",
        emptyTitle = "Nothing saved this week",
        emptyBody = "Links you save in the next 7 days collect here."
    )

    /**
     * Bookmarks marked as favorite (isFavorite = true)
     */
    data object Favorites : SmartCollection(
        id = "favorites",
        title = "Favorites",
        icon = Icons.Default.Star,
        countLabel = "Starred",
        countSuffix = "starred",
        emptyTitle = "No favorites yet",
        emptyBody = "Favorites will collect here once you can star a bookmark."
    )

    /**
     * Bookmarks with mediaType containing "video"
     */
    data object Videos : SmartCollection(
        id = "videos",
        title = "Videos",
        icon = Icons.Default.VideoLibrary,
        countLabel = "Videos",
        countSuffix = "videos",
        emptyTitle = "No videos yet",
        emptyBody = "Links to videos collect here."
    ) {
        override fun countLine(count: Int): String = if (count == 1) "1 video" else "$count videos"
    }

    companion object {
        /**
         * All available smart collections in display order
         */
        fun getAll(): List<SmartCollection> = listOf(
            ReadLater,
            RecentlyAdded,
            Favorites,
            Videos
        )

        fun getById(id: String): SmartCollection? = getAll().find { it.id == id }
    }
}

/**
 * UI state for a smart collection with bookmark count
 */
data class SmartCollectionWithCount(
    val collection: SmartCollection,
    val count: Int
)

package xyz.graphitenerd.tassel.model

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timeline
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
    val description: String,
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
        description = "Bookmarks you haven’t opened yet",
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
        description = "Added in the last 7 days",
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
        description = "Your starred bookmarks",
        countLabel = "Starred",
        countSuffix = "starred",
        emptyTitle = "No favorites yet",
        emptyBody = "Favorites will collect here once you can star a bookmark."
    )

    /**
     * Bookmarks with highest open count
     */
    data object MostVisited : SmartCollection(
        id = "most_visited",
        title = "Most visited",
        icon = Icons.Default.Timeline,
        description = "Your most accessed bookmarks",
        countLabel = "Opened most",
        countSuffix = "opened most",
        emptyTitle = "Nothing opened yet",
        emptyBody = "The bookmarks you open most collect here."
    )

    /**
     * Bookmarks with mediaType containing "video"
     */
    data object Videos : SmartCollection(
        id = "videos",
        title = "Videos",
        icon = Icons.Default.VideoLibrary,
        description = "Video bookmarks",
        countLabel = "Videos",
        countSuffix = "videos",
        emptyTitle = "No videos yet",
        emptyBody = "Links to videos collect here."
    ) {
        override fun countLine(count: Int): String = if (count == 1) "1 video" else "$count videos"
    }

    /**
     * Bookmarks opened in the last 24 hours
     */
    data object RecentlyViewed : SmartCollection(
        id = "recently_viewed",
        title = "Recently viewed",
        icon = Icons.Default.AccessTime,
        description = "Opened in the last 24 hours",
        countLabel = "Opened in the last 24 hours",
        countSuffix = "opened in the last 24 hours",
        emptyTitle = "Nothing opened today",
        emptyBody = "Bookmarks you open collect here for a day."
    )

    companion object {
        /**
         * All available smart collections in display order
         */
        fun getAll(): List<SmartCollection> = listOf(
            ReadLater,
            RecentlyAdded,
            Favorites,
            MostVisited,
            Videos,
            RecentlyViewed
        )

        /**
         * Get default/featured collections to show on home screen
         */
        fun getFeatured(): List<SmartCollection> = listOf(
            ReadLater,
            RecentlyAdded,
            Favorites,
            Videos
        )

        /**
         * Get collection by ID
         */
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

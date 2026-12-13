package xyz.graphitenerd.tassel.model

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** The id of the root folder, which every screen calls Home. */
const val HOME_FOLDER_ID = 1L

@Entity(
    tableName = "bookmark_folder",
    foreignKeys = [
        ForeignKey(
            entity = BookmarkFolder::class,
            parentColumns = arrayOf("id"),
            childColumns = arrayOf("parentId")
        )
    ],
    indices = [Index(value = ["parentId"])]
)
data class BookmarkFolder(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var name: String,
    var parentId: Long?
)

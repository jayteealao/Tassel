package xyz.graphitenerd.tassel.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlin.random.Random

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
    var parentId: Long?,
    /** False while this folder, or its place, still has to be sent to the cloud. */
    @ColumnInfo(defaultValue = "0") var synced: Boolean = false,
    /** The account whose cloud is known to have held this folder under this id; null when none is. */
    @ColumnInfo(name = "cloud_of") var cloudOf: String? = null
)

/**
 * A new folder id. The id is also the name of the cloud document, so it is drawn at random: ids that
 * count up from 1, as earlier versions gave, are the same on every phone. It stays far below the
 * largest number, because an earlier version of the app counts on from the highest id that it has.
 */
fun newFolderId(): Long = Random.nextLong(FIRST_RANDOM_FOLDER_ID, 1L shl 62)

/** No phone counts up to this id, so a folder with this id or a higher one is the same everywhere. */
const val FIRST_RANDOM_FOLDER_ID = 1L shl 32

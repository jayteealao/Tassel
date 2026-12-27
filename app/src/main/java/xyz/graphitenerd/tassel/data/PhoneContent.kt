package xyz.graphitenerd.tassel.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert

/**
 * What the phone knows of its bookmarks and folders as a whole, in one row.
 *
 * @property account The account that they belong to, also while nobody is signed in; null when nobody
 * has been since the phone was empty, and then they go to the next account that signs in
 * @property sessionUnfinished True from before a sign-in until its download is stored, and from the
 * moment a sign-out empties the phone. The session is kept by Firebase and the bookmarks here, so the
 * two cannot end in one step: an app that starts and finds this was closed in between, and ends the
 * session
 */
@Entity(tableName = "phone_content")
data class PhoneContent(
    val account: String? = null,
    @ColumnInfo(name = "session_unfinished") val sessionUnfinished: Boolean = false,
    @PrimaryKey val id: Int = 1
)

@Dao
interface PhoneContentDao {
    @Query("SELECT * FROM phone_content")
    suspend fun find(): PhoneContent?

    @Upsert
    suspend fun put(content: PhoneContent)
}

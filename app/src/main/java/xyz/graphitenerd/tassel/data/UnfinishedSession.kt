package xyz.graphitenerd.tassel.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query

/**
 * One row from before a sign-in until its download is stored, and from the moment a sign-out empties
 * the phone. The session is kept by Firebase and the bookmarks here, so the two cannot end in one
 * step: when the app starts and finds the row, it was closed in between, and it ends the session.
 */
@Entity(tableName = "unfinished_session")
data class UnfinishedSession(@PrimaryKey val id: Int)

@Dao
interface UnfinishedSessionDao {
    @Query("INSERT OR REPLACE INTO unfinished_session (id) VALUES (1)")
    suspend fun note()

    @Query("DELETE FROM unfinished_session")
    suspend fun clear()

    @Query("SELECT EXISTS(SELECT 1 FROM unfinished_session)")
    suspend fun exists(): Boolean
}

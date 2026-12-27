package xyz.graphitenerd.tassel.data

import androidx.room3.AutoMigration
import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.migration.AutoMigrationSpec
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder

@Database(
    entities = [
        Bookmark::class,
        BookmarkFolder::class,
        WaitingDelete::class,
        UnfinishedSession::class
    ],
    version = 5,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5, spec = CloudSyncColumns::class)
    ]
)
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun folderDao(): FolderDao
    abstract fun waitingDeleteDao(): WaitingDeleteDao
    abstract fun unfinishedSessionDao(): UnfinishedSessionDao
}

/** Version 5: what the cloud sync has to know, and the indexes for the date and the id. */
class CloudSyncColumns : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        // Earlier versions could store two bookmarks under one id: an edited link, and its old link
        // back from the cloud. The cloud has one document for an id, so both are kept by giving the
        // earlier row, the edited one, an id of its own; the later row came from the cloud.
        connection.execSQL(
            "UPDATE bookmark SET id = random(), synced = 0 " +
                "WHERE rowid NOT IN (SELECT MAX(rowid) FROM bookmark GROUP BY id)"
        )
        // Earlier versions never noted that an opened bookmark had to be sent.
        connection.execSQL("UPDATE bookmark SET open_waits = 1 WHERE isRead = 1 OR openCount > 0")
    }
}

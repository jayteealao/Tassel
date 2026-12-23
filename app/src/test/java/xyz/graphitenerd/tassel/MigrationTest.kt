package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.AppDatabase

/**
 * Proves that a database written by the earlier versions of the app opens at the current version
 * with every bookmark and folder, and every parent link, intact.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.S])
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file = context.getDatabasePath(TEST_DB)

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        file,
        AndroidSQLiteDriver(),
        AppDatabase::class
    )

    @Before
    fun clean() {
        context.deleteDatabase(TEST_DB)
    }

    @Test
    fun migrate3To4KeepsEveryRow() = runTest {
        val db3 = helper.createDatabase(3)
        seedFolders(db3)
        for (b in BOOKMARKS) {
            db3.execSQL(
                "INSERT INTO bookmark (id, rawUrl, url, title, folderId, creation_date, " +
                    "synced, isRead, isFavorite, openCount, last_opened) VALUES " +
                    "(${b.id}, '${b.rawUrl}', '${b.rawUrl}', '${b.title}', " +
                    "${b.folderId ?: "NULL"}, ${b.id * 1000}, ${b.synced}, 0, " +
                    "${b.isFavorite}, ${b.openCount}, NULL)"
            )
        }
        db3.close()

        val db = helper.runMigrationsAndValidate(4, emptyList())
        try {
            assertEquals(FOLDERS, folders(db))
            assertEquals(BOOKMARKS, bookmarks(db))
            val indices = indexNames(db, "Bookmark") + indexNames(db, "bookmark_folder")
            assertTrue(indices.toString(), "index_Bookmark_folderId" in indices)
            assertTrue(indices.toString(), "index_bookmark_folder_parentId" in indices)
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate1To4KeepsEveryRow() = runTest {
        val db1 = helper.createDatabase(1)
        seedFolders(db1)
        for (b in BOOKMARKS) {
            db1.execSQL(
                "INSERT INTO bookmark (id, rawUrl, url, title, folderId, creation_date) VALUES " +
                    "(${b.id}, '${b.rawUrl}', '${b.rawUrl}', '${b.title}', " +
                    "${b.folderId ?: "NULL"}, ${b.id * 1000})"
            )
        }
        db1.close()

        val db = helper.runMigrationsAndValidate(4, emptyList())
        try {
            assertEquals(FOLDERS, folders(db))
            // Columns added after version 1 take their defaults: synced is true, the rest are 0.
            val expected = BOOKMARKS.map { it.copy(synced = 1, isFavorite = 0, openCount = 0) }
            assertEquals(expected, bookmarks(db))
        } finally {
            db.close()
        }
    }

    @Test
    fun roomOpensMigratedFileThroughDaos() = runTest {
        val db3 = helper.createDatabase(3)
        seedFolders(db3)
        db3.execSQL(
            "INSERT INTO bookmark (id, rawUrl, folderId, creation_date) " +
                "VALUES (7, 'https://example.com/reading', 3, 7000)"
        )
        db3.close()
        helper.runMigrationsAndValidate(4, emptyList()).close()

        val room = Room.databaseBuilder(context, AppDatabase::class.java, file.path)
            .setDriver(AndroidSQLiteDriver())
            .allowMainThreadQueries()
            .build()
        try {
            val homeChildren = room.folderDao().getFolderChildren(1).map { it.name }.toSet()
            assertEquals(setOf("Work", "Personal", "undefined"), homeChildren)
            assertEquals(listOf("Reading"), room.folderDao().getFolderChildren(2).map { it.name })
            assertEquals(
                listOf("https://example.com/reading"),
                room.bookmarkDao().getBookmarksByFolderId(3).map { it.rawUrl }
            )
        } finally {
            room.close()
        }
    }

    private fun seedFolders(db: SQLiteConnection) {
        for (f in FOLDERS) {
            db.execSQL(
                "INSERT INTO bookmark_folder (id, name, parentId) VALUES " +
                    "(${f.id}, '${f.name}', ${f.parentId ?: "NULL"})"
            )
        }
    }

    private fun folders(db: SQLiteConnection): List<FolderRow> {
        val s = db.prepare("SELECT id, name, parentId FROM bookmark_folder ORDER BY id")
        try {
            val rows = mutableListOf<FolderRow>()
            while (s.step()) {
                rows +=
                    FolderRow(s.getLong(0), s.getText(1), if (s.isNull(2)) null else s.getLong(2))
            }
            return rows
        } finally {
            s.close()
        }
    }

    private fun bookmarks(db: SQLiteConnection): List<BookmarkRow> {
        val s = db.prepare(
            "SELECT rawUrl, id, title, folderId, isFavorite, openCount, synced " +
                "FROM bookmark ORDER BY rawUrl"
        )
        try {
            val rows = mutableListOf<BookmarkRow>()
            while (s.step()) {
                rows += BookmarkRow(
                    rawUrl = s.getText(0),
                    id = s.getLong(1),
                    title = s.getText(2),
                    folderId = if (s.isNull(3)) null else s.getLong(3),
                    isFavorite = s.getLong(4).toInt(),
                    openCount = s.getLong(5).toInt(),
                    synced = s.getLong(6).toInt()
                )
            }
            return rows
        } finally {
            s.close()
        }
    }

    private fun indexNames(db: SQLiteConnection, table: String): List<String> {
        // PRAGMA index_list columns: seq, name, unique, origin, partial.
        val s = db.prepare("PRAGMA index_list(`$table`)")
        try {
            val names = mutableListOf<String>()
            while (s.step()) names += s.getText(1)
            return names
        } finally {
            s.close()
        }
    }

    private data class FolderRow(val id: Long, val name: String, val parentId: Long?)

    private data class BookmarkRow(
        val rawUrl: String,
        val id: Long,
        val title: String,
        val folderId: Long?,
        val isFavorite: Int,
        val openCount: Int,
        val synced: Int
    )

    private companion object {
        const val TEST_DB = "migration-test.db"

        val FOLDERS = listOf(
            FolderRow(1, "home", null),
            FolderRow(2, "Work", 1),
            FolderRow(3, "Reading", 2),
            FolderRow(4, "Personal", 1),
            FolderRow(5, "undefined", 1)
        )

        val BOOKMARKS = listOf(
            BookmarkRow("https://a.example/home", 1, "In Home", 1, 1, 3, 0),
            BookmarkRow("https://b.example/reading", 2, "In Reading", 3, 0, 0, 1),
            BookmarkRow("https://c.example/personal", 3, "In Personal", 4, 0, 1, 0),
            BookmarkRow("https://d.example/loose", 4, "In no folder", null, 1, 0, 1)
        )
    }
}

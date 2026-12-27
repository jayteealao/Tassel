package xyz.graphitenerd.tassel

import android.content.Context
import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.di.DatabaseModule
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder

/**
 * Proves that a database written by any earlier version of the app opens at the current version,
 * through the app's own queries, with every bookmark, folder and mark intact.
 */
@RunWith(AndroidJUnit4::class)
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
    fun from1() = keepsEveryRow(1)

    @Test
    fun from2() = keepsEveryRow(2)

    @Test
    fun from3() = keepsEveryRow(3)

    @Test
    fun from4() = keepsEveryRow(4)

    /** An edited link and its old link, back from the cloud, could be stored under one id. */
    @Test
    fun two_rows_with_one_id_are_both_kept_and_get_an_id_each() = runTest {
        val old = helper.createDatabase(4)
        FOLDERS.forEach { insert(old, it) }
        insert(
            old,
            4,
            Bookmark(
                id = 7,
                rawUrl = "https://z.example/edited",
                title = "Mine",
                folderId = 2,
                synced = true
            )
        )
        insert(
            old,
            4,
            Bookmark(
                id = 7,
                rawUrl = "https://a.example/old",
                title = "Cloud",
                folderId = 3,
                synced = true
            )
        )
        insert(old, 4, Bookmark(id = 8, rawUrl = "https://b.example", folderId = 1, synced = true))
        old.close()

        val rows = migratedRows()

        assertEquals(3, rows.size)
        assertEquals(3, rows.map { it.id }.toSet().size)
        val edited = rows.single { it.title == "Mine" }
        assertTrue(edited.id != 7L && !edited.synced && edited.folderId == 2L)
        val back = rows.single { it.title == "Cloud" }
        assertTrue(back.id == 7L && back.synced && back.folderId == 3L)
        assertTrue(rows.single { it.id == 8L }.synced)
    }

    /**
     * The app's own builder, with its file name and callback, opens and migrates an old file. Its
     * bundled driver has no library for a computer, so the driver of the other tests runs here.
     */
    @Test
    fun the_builder_of_the_app_opens_an_old_file_and_keeps_it() = runTest {
        val appFile = context.getDatabasePath("AppDatabase")
        context.deleteDatabase(appFile.name)
        val old = helper.createDatabase(4)
        FOLDERS.forEach { insert(old, it) }
        BOOKMARKS.forEach { insert(old, 4, it) }
        old.close()
        file.copyTo(appFile)

        val room = DatabaseModule().appDatabase(context, Dispatchers.IO, AndroidSQLiteDriver())
        try {
            assertEquals(FOLDERS, room.folderDao().getFolders())
            val dao = room.bookmarkDao()
            assertEquals(
                BOOKMARKS.map { it.copy(openWaits = it.isRead || it.openCount > 0) }.toSet(),
                dao.getBookmarksById(dao.getAllBookmarkIds()).toSet()
            )
        } finally {
            room.close()
            context.deleteDatabase(appFile.name)
        }
    }

    private fun keepsEveryRow(version: Int) = runTest {
        val old = helper.createDatabase(version)
        FOLDERS.forEach { insert(old, it) }
        BOOKMARKS.forEach { insert(old, version, it) }
        old.close()

        val rows = migratedRows()

        // What an earlier version did not have yet takes its default: sent, not read, never opened.
        val expected = BOOKMARKS.map {
            when (version) {
                1 -> it.copy(
                    synced = true,
                    isRead = false,
                    isFavorite = false,
                    openCount = 0,
                    lastOpened = null
                )

                2 -> it.copy(isRead = false, isFavorite = false, openCount = 0, lastOpened = null)

                else -> it
            }
        }.map { it.copy(openWaits = it.isRead || it.openCount > 0) }
        assertEquals(expected.sortedBy { it.rawUrl }, rows.sortedBy { it.rawUrl })
    }

    /** Migrates and checks the tables, then opens the file as the app does and reads it. */
    private suspend fun migratedRows(): List<Bookmark> {
        helper.runMigrationsAndValidate(5, emptyList()).close()
        val room = Room.databaseBuilder(context, AppDatabase::class.java, file.path)
            .setDriver(AndroidSQLiteDriver())
            .build()
        try {
            // No folder counts as known to the cloud, so each is compared with it before it is sent.
            assertEquals(FOLDERS, room.folderDao().getFolders())
            assertEquals(
                FOLDERS.filter { it.parentId == 1L }.map { it.id },
                room.folderDao().getWaitingFolders().map { it.id }
            )
            return room.bookmarkDao().getBookmarksById(room.bookmarkDao().getAllBookmarkIds())
        } finally {
            room.close()
        }
    }

    private fun insert(db: SQLiteConnection, folder: BookmarkFolder) = db.insert(
        "bookmark_folder",
        mapOf("id" to folder.id, "name" to folder.name, "parentId" to folder.parentId)
    )

    private fun insert(db: SQLiteConnection, version: Int, b: Bookmark) {
        val first = mapOf(
            "id" to b.id, "rawUrl" to b.rawUrl, "url" to b.url, "title" to b.title, "desc" to b.desc,
            "imageUrl" to b.imageUrl, "name" to b.name, "mediaType" to b.mediaType,
            "favIcon" to b.favIcon, "folderId" to b.folderId, "creation_date" to b.creationDate
        )
        val synced = mapOf("synced" to b.synced)
        val marks = mapOf(
            "isRead" to b.isRead,
            "isFavorite" to b.isFavorite,
            "openCount" to b.openCount,
            "last_opened" to b.lastOpened
        )
        db.insert(
            "bookmark",
            first + (if (version > 1) synced else emptyMap()) +
                (if (version > 2) marks else emptyMap())
        )
    }

    private fun SQLiteConnection.insert(table: String, values: Map<String, Any?>) {
        val columns = values.keys.joinToString { "`$it`" }
        val literals = values.values.joinToString {
            when (it) {
                null -> "NULL"
                is String -> "'" + it.replace("'", "''") + "'"
                is Boolean -> if (it) "1" else "0"
                else -> it.toString()
            }
        }
        execSQL("INSERT INTO `$table` ($columns) VALUES ($literals)")
    }

    private companion object {
        const val TEST_DB = "migration-test.db"

        val FOLDERS = listOf(
            BookmarkFolder(1, "home", null),
            BookmarkFolder(2, "Work", 1),
            BookmarkFolder(3, "Reading", 2),
            BookmarkFolder(4, "", 1),
            BookmarkFolder(5, "undefined", 1),
            BookmarkFolder(6, "Work", 1),
            BookmarkFolder(70_000_000_000, "It's \"odd\" 📚", 3)
        )

        val BOOKMARKS = listOf(
            Bookmark(
                id = 1, rawUrl = "https://a.example/full", url = "https://a.example/", title = "It's full",
                desc = "50% \"quoted\"\nsecond line", imageUrl = "null", name = "Ä 📚", mediaType = "video.other",
                favIcon = "", folderId = 70_000_000_000, creationDate = 1_700_000_000_000, synced = false,
                isRead = true, isFavorite = true, openCount = 3, lastOpened = 1_700_000_000_500
            ),
            Bookmark(
                id = 0,
                rawUrl = "",
                title = "",
                folderId = 1,
                creationDate = 0,
                synced = true
            ),
            Bookmark(
                id = -5,
                rawUrl = "no link at all",
                folderId = null,
                creationDate = -1,
                synced = false,
                isFavorite = true
            ),
            Bookmark(
                id = Long.MIN_VALUE,
                rawUrl = "https://b.example/%C3%A4?q='x'&a=%",
                folderId = 4,
                creationDate = 5,
                synced = true,
                openCount = Int.MAX_VALUE
            ),
            Bookmark(
                id = Long.MAX_VALUE,
                rawUrl = "HTTPS://B.example/",
                folderId = 3,
                creationDate = 253_402_300_800_000,
                synced = true,
                isRead = true,
                lastOpened = -7
            )
        )
    }
}

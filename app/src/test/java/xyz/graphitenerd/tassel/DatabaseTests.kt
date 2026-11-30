package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.MatcherAssert.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.BookmarkDao
import xyz.graphitenerd.tassel.model.Bookmark

// @RunWith(RobolectricTestRunner::class)
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class DatabaseEntityReadWriteTest {
    private lateinit var bookmarkDao: BookmarkDao
    private lateinit var db: AppDatabase

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries()
            .build()
        bookmarkDao = db.bookmarkDao()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        db.close()
    }

    @Test
    @Throws(Exception::class)
    fun writeUserAndReadInList() = runTest {
        val bookmark: Bookmark = TestUtil.createBookmarks()
        bookmarkDao.addBookmark(bookmark)

        val byId = bookmarkDao.getBookmarkById(bookmark.id)

        assertThat(byId, equalTo(bookmark))
    }
}

class TestUtil {
    companion object {
        fun createBookmarks(): Bookmark = Bookmark(
            rawUrl = "https://developer.android.com/reference/kotlin/androidx/compose/ui/Modifier"
        )
    }
}

package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class NewBookmarkViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: BookmarkRepository
    private lateinit var folderRepository: FolderRepository
    private val storageService = mock(StorageServiceImpl::class.java)
    private val accountService = mock(AccountServiceImpl::class.java)
    var viewModel: NewBookmarkViewModel? = null

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Before
    fun createViewModel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scope = TestScope(mainDispatcherRule.testDispatcher)
        repository = BookmarkRepository(
            bookmarkDao = db.bookmarkDao(),
            storageService = storageService,
            accountService = accountService,
            scope = scope
        )
        folderRepository = FolderRepository(
            folderDao = db.folderDao(),
            storageService = storageService,
            accountService = accountService,
            scope = scope
        )
        folderRepository.insertFolder(BookmarkFolder(id = 1, name = "HOME", parentId = null))
        folders.forEach { folderRepository.insertFolder(it) }
        repository.addBookmarks(bookmarks)

        viewModel = NewBookmarkViewModel(
            repository,
            folderRepository,
            mainDispatcherRule.testDispatcher
        )
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun testLoadingBookmarksForEditing() = runTest {
        viewModel?.loadBookmark(5327466503284867000)

        assertEquals(
            viewModel?.bookmarkForm?.state?.value?.address?.value,
            repository.getBookmarkById(5327466503284867000).rawUrl
        )

        assertEquals(
            viewModel?.bookmarkForm?.state?.value?.title?.value,
            repository.getBookmarkById(5327466503284867000).title
        )

        assertEquals(
            viewModel?.bookmarkForm?.state?.value?.folderTree?.value?.folderId,
            repository.getBookmarkById(5327466503284867000).folderId
        )
    }

    @Test
    fun testResettingFormStateafterLoading() = runTest {
        viewModel?.loadBookmark(5327466503284867000)

        assertEquals(
            viewModel?.bookmarkForm?.state?.value?.address?.value,
            repository.getBookmarkById(5327466503284867000).rawUrl
        )

        viewModel?.resetForm()

        assertEquals(
            viewModel?.bookmarkForm?.state?.value?.address?.value,
            null
        )


    }

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule constructor(
    val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
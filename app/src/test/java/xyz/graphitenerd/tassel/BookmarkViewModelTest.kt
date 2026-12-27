package xyz.graphitenerd.tassel

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.BookmarkDao
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
open class BookmarkViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var bookmarkDao: BookmarkDao
    private lateinit var db: AppDatabase
    private lateinit var repository: IBookmarkRepository
    private lateinit var folderRepository: FolderRepository
    private val storageService = mock(StorageServiceImpl::class.java)
    private val accountService = mock(AccountServiceImpl::class.java)
    private lateinit var viewModel: BookmarkViewModel

    private val testDispatcher = mainDispatcherRule.testDispatcher
    private val testScope = TestScope(testDispatcher)

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries()
            .build()
        bookmarkDao = db.bookmarkDao()
        // A cold start with somebody signed in.
        whenever(accountService.hasUser()).thenReturn(true)
        whenever(accountService.getUserId()).thenReturn("uid")
        repository = BookmarkRepository(
            bookmarkDao = bookmarkDao,
            storageService = storageService,
            accountService = accountService,
            scope = testScope
        )

        folderRepository = FolderRepository(
            folderDao = db.folderDao(),
            storageService = storageService,
            accountService = accountService,
            scope = testScope
        )
        viewModel = BookmarkViewModel(
            bookmarkRepository = repository as BookmarkRepository,
            folderRepository = folderRepository,
            storageService = storageService,
            accountService = accountService
        )

        runTest {
            db.folderDao().insertFolder(
                BookmarkFolder(
                    id = 1,
                    name = "HOME",
                    parentId = null
                )
            )
            folders.forEach {
                db.folderDao().insertFolder(it)
            }
            advanceUntilIdle()
        }
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        db.close()
    }

    @Test
    fun `a cold start while signed in points the cloud store at that person`() = testScope.runTest {
        verify(storageService, atLeastOnce()).setUserId("uid")
    }
}

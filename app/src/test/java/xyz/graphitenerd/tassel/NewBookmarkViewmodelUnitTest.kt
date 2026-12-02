package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.BOOKMARK_GONE
import xyz.graphitenerd.tassel.screens.create.BookmarkFormState
import xyz.graphitenerd.tassel.screens.create.LINK_ERROR
import xyz.graphitenerd.tassel.screens.create.LINK_TAKEN
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.StorageServiceImpl
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode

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
        // Queries run on the test dispatcher, so the ViewModel's launches finish before each assert.
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCoroutineContext(mainDispatcherRule.testDispatcher)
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
        runTest {
            folderRepository.insertFolder(BookmarkFolder(id = 1, name = "HOME", parentId = null))
            folders.forEach { folderRepository.insertFolder(it) }
            repository.addBookmarks(bookmarks)
        }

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
        val stored = repository.getBookmarkById(5327466503284867000)
        viewModel?.loadBookmark(stored.id)
        // The folder is read after the bookmark, so wait for both.
        formWhen { it.isEdit && it.folderId == stored.folderId }

        assertEquals(
            form()?.address,
            repository.getBookmarkById(5327466503284867000).rawUrl
        )

        assertEquals(
            form()?.title,
            repository.getBookmarkById(5327466503284867000).title
        )

        assertEquals(
            form()?.folderId,
            repository.getBookmarkById(5327466503284867000).folderId
        )
    }

    @Test
    fun testResettingFormStateafterLoading() = runTest {
        val stored = repository.getBookmarkById(5327466503284867000)
        viewModel?.loadBookmark(stored.id)
        // The folder is read after the bookmark, so wait for both.
        formWhen { it.isEdit && it.folderId == stored.folderId }

        assertEquals(
            form()?.address,
            repository.getBookmarkById(5327466503284867000).rawUrl
        )

        viewModel?.resetForm()
        formWhen { !it.isEdit }

        assertEquals(
            form()?.address,
            ""
        )
    }

    /** The form as the screen reads it, once pending state changes are applied. */
    private fun form(): BookmarkFormState? {
        repeat(3) {
            Snapshot.sendApplyNotifications()
            mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
        }
        return viewModel?.form?.value
    }

    /**
     * The form once [ready] holds. A stored bookmark is read on the database's own thread, so the
     * form fills in a moment after [NewBookmarkViewModel.loadBookmark] returns. On a busy machine
     * that moment can be seconds, so the wait is long, and a form that never gets ready fails here
     * as a timeout instead of as a wrong value in the test's own assertions.
     */
    private fun formWhen(ready: (BookmarkFormState) -> Boolean): BookmarkFormState? {
        val deadline = System.nanoTime() + 30_000_000_000L
        var state = form()
        while (state != null && !ready(state)) {
            check(System.nanoTime() < deadline) { "The form did not get ready in 30 s: $state" }
            Thread.sleep(5)
            state = form()
        }
        return state
    }

    private fun formFolder() = form()

    @Test
    fun startNew_in_a_folder_saves_there() = runTest {
        folderRepository.insertFolder(BookmarkFolder(id = 20, name = "Work", parentId = 1))
        val vm = viewModel!!

        vm.startNew(20)
        formWhen { it.folderId == 20L }

        assertEquals(20L, formFolder()?.folderId)
        assertEquals("Save in: Work", FolderSheetCopy.saveInSpoken(vm.saveInLabel()))
    }

    @Test
    fun startNew_at_home_reads_save_in_home() = runTest {
        val vm = viewModel!!

        vm.startNew(1)

        assertEquals(1L, formFolder()?.folderId)
        assertEquals("Save in: Home", FolderSheetCopy.saveInSpoken(vm.saveInLabel()))
    }

    @Test
    fun startNew_with_a_missing_folder_saves_at_home() = runTest {
        viewModel!!.startNew(999)

        assertEquals(1L, formFolder()?.folderId)
    }

    @Test
    fun a_folder_made_while_choosing_is_picked_and_saved_in() = runTest {
        val vm = viewModel!!
        vm.startNew(1)
        vm.openChooseSheet()
        assertEquals("Save in", FolderSheetCopy.title(vm.folderSheet.state.value.mode))
        assertEquals(
            "Now: Home",
            FolderSheetCopy.subtitle(
                vm.folderSheet.state.value.mode,
                vm.folderSheet.state.value.path
            )
        )

        vm.folderSheet.startCreate()
        vm.folderSheet.onNameChange("Rust")
        vm.folderSheet.submitCreate()

        val rust = folderRepository.getFoldersByParentId(1).single { it.name == "Rust" }
        val state = vm.folderSheet.state.value
        assertTrue(state.mode is FolderSheetMode.Choose)
        assertEquals(rust.id, state.pickedId)

        vm.confirmChoose()
        formWhen { it.folderId == rust.id }

        assertEquals(rust.id, formFolder()?.folderId)
        assertFalse(vm.folderSheet.state.value.visible)
    }

    @Test
    fun empty_and_duplicate_names_are_refused() = runTest {
        folderRepository.insertFolder(BookmarkFolder(id = 20, name = "Work", parentId = 1))
        val vm = viewModel!!
        vm.startNew(1)
        vm.openChooseSheet()
        vm.folderSheet.startCreate()

        vm.folderSheet.onNameChange("  ")
        vm.folderSheet.submitCreate()
        assertEquals("Name the folder.", vm.folderSheet.state.value.create?.error)

        vm.folderSheet.onNameChange("work")
        vm.folderSheet.submitCreate()
        assertEquals(
            "Home already has a folder named work. Pick another name.",
            vm.folderSheet.state.value.create?.error
        )
        assertEquals(
            1,
            folderRepository.getFoldersByParentId(1).count {
                it.name.equals("work", ignoreCase = true)
            }
        )
    }

    @Test(timeout = 10_000)
    fun opening_reads_no_folder_and_starts_at_home() {
        val fake = FakeRepository()
        val stalled = object : IFolderRepository by fake {
            override suspend fun getFolderById(id: Long): BookmarkFolder = awaitCancellation()

            override suspend fun getFoldersByParentId(id: Long?): List<BookmarkFolder> =
                awaitCancellation()

            override suspend fun getFolders(): List<BookmarkFolder> = awaitCancellation()
        }

        val vm = NewBookmarkViewModel(fake, stalled, mainDispatcherRule.testDispatcher)
        Snapshot.sendApplyNotifications()
        mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

        // The form is ready at Home although every folder read would hang.
        assertEquals(1L, vm.form.value.folderId)
        assertEquals("Home", vm.form.value.folderLabel)
    }

    @Test
    fun editing_a_bookmark_saves_it_in_its_own_folder() = runTest {
        folderRepository.insertFolder(BookmarkFolder(id = 20, name = "Work", parentId = 1))
        val bookmark = repository.getBookmarkById(5327466503284867000)
        repository.addBookmark(bookmark.copy(folderId = 20))

        viewModel!!.loadBookmark(bookmark.id)
        // The folder's name is read after the bookmark, so wait for both.
        formWhen { it.isEdit && it.folderLabel == "Work" }

        assertEquals(20L, formFolder()?.folderId)
        assertEquals("Work", formFolder()?.folderLabel)
    }

    /** A form opened on the Edit route of [id], as the navigation opens it. */
    private fun editForm(id: Long): NewBookmarkViewModel = NewBookmarkViewModel(
        repository,
        folderRepository,
        mainDispatcherRule.testDispatcher,
        SavedStateHandle(),
        TasselRoute.EditBookmark(id)
    ).also { viewModel = it }

    /** Saves the form and waits until the save finished or failed. */
    private fun save(vm: NewBookmarkViewModel) {
        vm.saveBookmarkForm()
        val deadline = System.nanoTime() + 30_000_000_000L
        do {
            form()
            if (!vm.uiState.value.isSaving) break
            Thread.sleep(5)
        } while (System.nanoTime() < deadline)
    }

    @Test
    fun theEditRouteLoadsTheBookmarkIntoTheFields() = runTest {
        val stored = repository.getBookmarkById(EDITED_ID)
        val vm = editForm(EDITED_ID)

        val loaded = formWhen { it.isEdit && !it.loading }

        assertFalse(loaded!!.loading)
        assertEquals(stored.rawUrl, vm.addressField.text.toString())
        assertEquals(stored.title, vm.titleField.text.toString())
        assertTrue(loaded.canSave)
    }

    @Test
    fun whileTheBookmarkLoadsTheFormIsLoadingAndCannotSave() {
        val fake = FakeRepository()
        val stalled = object : IFolderRepository by fake {
            override suspend fun getFolderById(id: Long): BookmarkFolder = awaitCancellation()
        }
        val vm = NewBookmarkViewModel(
            fake,
            stalled,
            mainDispatcherRule.testDispatcher,
            SavedStateHandle(),
            TasselRoute.EditBookmark(EDITED_ID)
        )
        viewModel = vm

        val state = formWhen { it.loading }

        assertTrue(state!!.loading)
        assertFalse(state.canSave)
        assertTrue(vm.opensForEdit)
    }

    @Test
    fun aChangedTitleIsSavedAndTheFolderKept() = runTest {
        val stored = repository.getBookmarkById(EDITED_ID)
        val vm = editForm(EDITED_ID)
        formWhen { it.isEdit && !it.loading }

        vm.titleField.setTextAndPlaceCursorAtEnd("Rich text in Compose")
        formWhen { it.title == "Rich text in Compose" }
        save(vm)

        val saved = repository.getBookmarkById(EDITED_ID)
        assertTrue(vm.uiState.value.bookmarkSaved)
        assertEquals("Rich text in Compose", saved.title)
        assertEquals(stored.folderId, saved.folderId)
        assertEquals(stored.rawUrl, saved.rawUrl)
    }

    @Test
    fun aChangedLinkIsSaved() = runTest {
        val vm = editForm(EDITED_ID)
        formWhen { it.isEdit && !it.loading }

        vm.addressField.setTextAndPlaceCursorAtEnd("ardia.dev")
        formWhen { it.address == "ardia.dev" }
        save(vm)

        val saved = repository.getBookmarkById(EDITED_ID)
        assertEquals("https://ardia.dev", saved.rawUrl)
        assertEquals("https://ardia.dev", saved.url)
        // The bookmark moved to its new link; no copy stays under the old one.
        assertEquals(1, repository.getBookmarksById(listOf(EDITED_ID)).size)
    }

    @Test
    fun aLinkThatAnotherBookmarkHasIsRefusedAndNothingChanges() = runTest {
        val other = Bookmark(id = 42, rawUrl = "https://ardia.dev", title = "Ardia", folderId = 1)
        repository.addBookmark(other)
        val stored = repository.getBookmarkById(EDITED_ID)
        val vm = editForm(EDITED_ID)
        formWhen { it.isEdit && !it.loading }

        vm.addressField.setTextAndPlaceCursorAtEnd("ardia.dev")
        formWhen { it.address == "ardia.dev" }
        save(vm)

        assertEquals(LINK_TAKEN, vm.uiState.value.saveError)
        assertFalse(vm.uiState.value.bookmarkSaved)
        assertEquals(stored, repository.getBookmarkById(EDITED_ID))
        assertEquals(other, repository.getBookmarkById(42))
    }

    @Test
    fun anEditOfABookmarkThatIsGoneSaysSoAndDoesNotCrash() = runTest {
        val vm = editForm(404L)

        val deadline = System.nanoTime() + 30_000_000_000L
        while (vm.uiState.value.saveError == null && System.nanoTime() < deadline) {
            form()
            Thread.sleep(5)
        }

        assertEquals(BOOKMARK_GONE, vm.uiState.value.saveError)
        assertFalse(form()!!.canSave)
    }

    @Test
    fun textThatIsNotALinkShowsTheErrorAndSavesNothing() = runTest {
        val vm = viewModel!!
        vm.startNew(1)

        vm.addressField.setTextAndPlaceCursorAtEnd("ardia dev")
        val state = formWhen { it.address == "ardia dev" }!!

        assertEquals(LINK_ERROR, state.linkError)
        assertFalse(state.canSave)
        vm.saveBookmarkForm()
        form()
        assertFalse(vm.uiState.value.isSaving)
        assertFalse(vm.uiState.value.bookmarkSaved)
    }

    @Test
    fun aBlankLinkShowsNoErrorAndCannotSave() = runTest {
        val vm = viewModel!!
        vm.startNew(1)

        val state = form()!!

        assertNull(state.linkError)
        assertFalse(state.canSave)
    }

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }
}

/** A bookmark of the fixtures that the Edit tests open. */
private const val EDITED_ID = 5327466503284867000

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule constructor(
    val testDispatcher: TestDispatcher = UnconfinedTestDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

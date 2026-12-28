package xyz.graphitenerd.tassel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkChange
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.share.LinkPreview
import xyz.graphitenerd.tassel.screens.share.LinkPreviewer
import xyz.graphitenerd.tassel.screens.share.PREVIEW_TIMEOUT_MS
import xyz.graphitenerd.tassel.screens.share.PageDetails
import xyz.graphitenerd.tassel.screens.share.PreviewPhase
import xyz.graphitenerd.tassel.screens.share.SharePhase
import xyz.graphitenerd.tassel.screens.share.ShareViewModel
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode

/**
 * A shared link is stored once, right after it is found and before any network, in the app
 * scope, so leaving the sheet cannot lose it. The preview fills in the same bookmark, and the
 * folder change, Undo, the cloud copy and a restored process act on that one bookmark.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ShareViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val dispatcher get() = mainDispatcherRule.testDispatcher
    private val appScope by lazy { TestScope(dispatcher) }
    private val store = ViewModelStore()
    private var built = 0

    private val shareFolders = listOf(
        BookmarkFolder(id = 1, name = "Home", parentId = null),
        BookmarkFolder(id = 20, name = "Work", parentId = 1)
    )

    private val ardia = LinkPreview(
        url = "https://ardia.dev/",
        title = "Ardia — notes on building calm software",
        description = "Essays",
        favicon = "https://ardia.dev/favicon.ico",
        thumbnail = null,
        name = "Ardia",
        mediaType = "website"
    )

    private fun repo(vararg seed: Bookmark) = FakeRepository(seed.toList(), shareFolders)

    private fun build(
        bookmarks: IBookmarkRepository,
        folders: FakeRepository,
        previewer: LinkPreviewer,
        handle: SavedStateHandle = SavedStateHandle()
    ): ShareViewModel {
        val factory = object : ViewModelProvider.Factory {
            // sdlc-debt: the factory builds only ShareViewModel, so the cast is unchecked; the
            // viewModelFactory { initializer { } } builder of lifecycle would type it if more tests need one.
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ShareViewModel(
                    bookmarks,
                    folders,
                    PageDetails(bookmarks, previewer),
                    dispatcher,
                    appScope,
                    handle
                ) as T
        }
        return ViewModelProvider(store, factory)["share${built++}", ShareViewModel::class.java]
    }

    // sdlc-debt: the fake keeps its rows in a StateFlow behind the Flow type, so this cast relies on
    // its inside; a FakeRepository.rows accessor would let the tests read them without the cast.
    @Suppress("UNCHECKED_CAST")
    private fun rows(repo: FakeRepository): List<Bookmark> =
        (repo.getAllBookmarks() as StateFlow<List<Bookmark>>).value

    private fun runNow() = dispatcher.scheduler.runCurrent()

    private fun runAll() = dispatcher.scheduler.advanceUntilIdle()

    /** The keys a process that died would hand the next model. */
    private fun afterDeath(handle: SavedStateHandle) =
        SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })

    @Test
    fun a_shared_link_is_saved_once_before_the_preview_and_survives_leaving() {
        val repo = repo()
        val gate = CompletableDeferred<LinkPreview?>()
        var storedWhenPreviewStarted: Bookmark? = null
        val vm = build(repo, repo, { url ->
            storedWhenPreviewStarted = rows(repo).singleOrNull { it.rawUrl == url }
            gate.await()
        })

        vm.start("https://ardia.dev/", null)
        runNow()

        assertNotNull("saved before the preview fetch", storedWhenPreviewStarted)
        val saved = rows(repo).single()
        assertEquals("https://ardia.dev/", saved.rawUrl)
        assertEquals(1L, saved.folderId)
        assertFalse(saved.synced)
        vm.state.value.let {
            assertEquals(SharePhase.Saved, it.phase)
            assertEquals(PreviewPhase.Loading, it.preview)
            assertEquals("Home", it.folderLabel)
        }

        // Back clears the model; the preview still lands on the same bookmark.
        store.clear()
        runNow()
        gate.complete(ardia)
        runNow()

        val enriched = rows(repo).single()
        assertEquals(saved.id, enriched.id)
        assertEquals(ardia.title, enriched.title)
        vm.state.value.let {
            assertEquals(PreviewPhase.Ready, it.preview)
            assertEquals(ardia.title, it.title)
            assertEquals("ardia.dev", it.host)
        }
    }

    @Test
    fun leaving_before_anything_ran_still_saves_the_link() {
        val repo = repo()
        val vm = build(repo, repo, { null })

        vm.start("https://goldsborough.me/rust/web/tutorial/", null)
        store.clear()
        runAll()

        assertEquals(
            listOf("https://goldsborough.me/rust/web/tutorial/"),
            rows(repo).map { it.rawUrl }
        )
    }

    @Test
    fun a_failing_repository_never_reaches_the_app_scope() {
        // The bookmark is deleted elsewhere while its preview loads.
        val base = repo()
        val gone = object : IBookmarkRepository by base {
            override suspend fun getBookmarkById(id: Long): Bookmark =
                throw IllegalStateException("the bookmark went away")

            override suspend fun fillIn(id: Long, fill: (Bookmark) -> Bookmark) =
                Bookmark(rawUrl = "").let { BookmarkChange(it, fill(getBookmarkById(id))) }
        }
        val vm = build(gone, base, { ardia })
        vm.start("https://ardia.dev/", null)
        runAll()
        vm.close()
        runAll()
        assertEquals(SharePhase.Saved, vm.state.value.phase)
        assertEquals(PreviewPhase.Unavailable, vm.state.value.preview)
        assertEquals(1, rows(base).size)

        // The cloud copy fails when the sheet closes.
        val offlineBase = repo()
        val offline = object : IBookmarkRepository by offlineBase {
            override fun sendToCloud() = throw IOException("offline")
        }
        val closing = build(offline, offlineBase, { ardia })
        closing.start("https://ardia.dev/", null)
        runAll()
        closing.close()
        runAll()
        assertTrue(closing.state.value.closed)
        assertFalse(rows(offlineBase).single().synced)

        assertTrue(appScope.coroutineContext[Job]!!.isActive)

        // Each failure leaves a line that names its kind, and nothing of the link or the message.
        val lines = ShadowLog.getLogsForTag("ShareViewModel")
        assertEquals(
            listOf("IllegalStateException", "IOException")
                .map { "Work on a shared link failed: $it" },
            lines.map { it.msg }
        )
        assertTrue(lines.all { it.throwable == null })
    }

    @Test
    fun a_failed_preview_keeps_the_saved_link() {
        val failures = listOf<LinkPreviewer>(
            LinkPreviewer { throw IOException("no network") },
            LinkPreviewer { null },
            LinkPreviewer { awaitCancellation() }
        )
        failures.forEachIndexed { i, previewer ->
            val repo = repo()
            val link = "https://offline.example/$i"
            val vm = build(repo, repo, previewer)

            vm.start(link, null)
            runNow()
            dispatcher.scheduler.advanceTimeBy(PREVIEW_TIMEOUT_MS + 1)
            runAll()

            val row = rows(repo).single()
            assertEquals(link, row.rawUrl)
            assertEquals(link, row.url)
            assertEquals(SharePhase.Saved, vm.state.value.phase)
            assertEquals("case $i", PreviewPhase.Unavailable, vm.state.value.preview)
        }
    }

    @Test
    fun text_without_a_link_saves_nothing_and_two_links_save_the_first() {
        val repo = repo()
        val none = build(repo, repo, { ardia })
        none.start("check this out later", null)
        runAll()
        assertEquals(SharePhase.NoLink, none.state.value.phase)
        assertEquals("check this out later", none.state.value.sharedText)
        assertTrue(rows(repo).isEmpty())

        val two = build(repo, repo, { null })
        two.start("two: https://one.example/a and https://two.example/b", null)
        runAll()
        assertEquals(listOf("https://one.example/a"), rows(repo).map { it.rawUrl })
    }

    @Test
    fun undo_deletes_a_new_link_and_keeps_one_that_was_already_saved() {
        val repo = repo()
        val vm = build(repo, repo, { ardia })
        vm.start("https://ardia.dev/", null)
        runAll()
        vm.undo()
        runAll()
        assertTrue(rows(repo).none { it.rawUrl == "https://ardia.dev/" })
        assertTrue(vm.state.value.closed)

        val old = Bookmark(id = 77, rawUrl = "https://kept.example/", title = "Kept", folderId = 20)
        val withOld = repo(old)
        val previewCalls = mutableListOf<String>()
        val again = build(withOld, withOld, { previewCalls += it; ardia })
        again.start("https://kept.example/", null)
        runAll()
        assertEquals(listOf(old), rows(withOld))
        assertEquals("Work", again.state.value.folderLabel)
        assertEquals(PreviewPhase.Ready, again.state.value.preview)
        assertEquals("Kept", again.state.value.title)
        assertTrue(previewCalls.isEmpty())

        again.undo()
        runAll()
        assertEquals(listOf(old), rows(withOld))
    }

    @Test
    fun the_card_closes_when_the_phone_is_emptied() {
        val old = Bookmark(id = 77, rawUrl = "https://kept.example/", title = "Kept", folderId = 20)
        val repo = repo(old)
        val vm = build(repo, repo, { ardia })
        vm.start("https://kept.example/", null)
        runAll()
        assertEquals("Work", vm.state.value.folderLabel)
        assertFalse(vm.state.value.closed)

        repo.emptied.value++
        runAll()

        assertTrue(vm.state.value.closed)
    }

    @Test
    fun change_folder_moves_the_saved_link_and_survives_the_preview() {
        val repo = repo()
        val gate = CompletableDeferred<LinkPreview?>()
        val vm = build(repo, repo, { gate.await() })
        vm.start("https://ardia.dev/", null)
        runNow()

        vm.changeFolder()
        runNow()
        val sheet = vm.folderSheet.state.value
        assertTrue(sheet.visible)
        assertTrue(sheet.mode is FolderSheetMode.Choose)
        assertEquals(listOf(20L), sheet.rows.map { it.id })

        vm.folderSheet.pick(20)
        vm.confirmFolder()
        runNow()
        assertEquals(20L, rows(repo).single().folderId)
        assertEquals("Work", vm.state.value.folderLabel)
        assertFalse(vm.folderSheet.state.value.visible)

        gate.complete(ardia)
        runNow()
        assertEquals(20L, rows(repo).single().folderId)
        assertEquals(ardia.title, rows(repo).single().title)
    }

    @Test
    fun a_restored_process_shows_the_same_bookmark_and_writes_nothing() {
        val repo = repo()
        val handle = SavedStateHandle()
        val first = build(repo, repo, { ardia }, handle)
        first.start("https://ardia.dev/", null)
        runAll()
        val saved = rows(repo).single()

        var calls = 0
        val restored = build(repo, repo, { calls++; ardia }, afterDeath(handle))
        restored.start("https://ardia.dev/", null)
        runAll()
        assertEquals(listOf(saved), rows(repo))
        assertEquals(0, calls)
        assertEquals(SharePhase.Saved, restored.state.value.phase)
        assertEquals(PreviewPhase.Ready, restored.state.value.preview)

        // A second start on the same model (the activity recreated) writes nothing.
        restored.start("https://other.example/", null)
        runAll()
        assertEquals(listOf(saved), rows(repo))

        val undoneHandle = SavedStateHandle()
        val undone = build(repo, repo, { null }, undoneHandle)
        undone.start("https://undo.example/", null)
        runAll()
        undone.undo()
        runAll()
        val afterUndo = build(repo, repo, { null }, afterDeath(undoneHandle))
        afterUndo.start("https://undo.example/", null)
        runAll()
        assertTrue(afterUndo.state.value.closed)
        assertNull(rows(repo).firstOrNull { it.rawUrl == "https://undo.example/" })
    }

    @Test
    fun undo_after_a_restored_process_puts_a_known_link_back_in_its_folder() {
        val kept = Bookmark(id = 77, rawUrl = "https://kept.example/", title = "Kept", folderId = 1)
        val repo = repo(kept)
        val handle = SavedStateHandle()
        val first = build(repo, repo, { null }, handle)
        first.start("https://kept.example/", null)
        runAll()
        first.changeFolder()
        runAll()
        first.folderSheet.pick(20)
        first.confirmFolder()
        runAll()
        assertEquals(20L, repo.folderOf(77))

        val restored = build(repo, repo, { null }, afterDeath(handle))
        restored.start("https://kept.example/", null)
        runAll()
        restored.undo()
        runAll()

        assertEquals(1L, repo.folderOf(77))
    }

    @Test
    fun close_sends_the_final_bookmark_once_and_undo_sends_nothing() {
        val repo = repo()
        val vm = build(repo, repo, { ardia })
        vm.start("https://ardia.dev/", null)
        // Closed before the preview is in: the upload must wait for the title.
        vm.close()
        vm.close()
        runAll()
        assertEquals(listOf(ardia.title), repo.cloudSaves.map { it.title })
        assertTrue(vm.state.value.closed)

        // Undo keeps a link that was already saved, so an upload after it would have something to send.
        val undoRepo = repo(Bookmark(rawUrl = "https://ardia.dev/", title = "Ardia"))
        val undone = build(undoRepo, undoRepo, { ardia })
        undone.start("https://ardia.dev/", null)
        runAll()
        undone.undo()
        undone.close()
        runAll()
        assertTrue(undoRepo.cloudSaves.isEmpty())
    }
}

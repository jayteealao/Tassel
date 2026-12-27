package xyz.graphitenerd.tassel

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.screens.create.SaveError
import xyz.graphitenerd.tassel.screens.share.LinkPreview
import xyz.graphitenerd.tassel.screens.share.LinkPreviewer

/** The form of Add on a simulated clock, with pages that take 5 seconds to answer. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SaveBeforePageTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val clock get() = main.testDispatcher.scheduler
    private val screens = ViewModelStore()
    private val asked = mutableListOf<String>()
    private var answers = true
    private val slowPage = LinkPreviewer { link ->
        asked += link
        delay(PAGE_MS)
        val name = link.substringAfterLast('/')
        LinkPreview(link, "Title of $name", "Text of $name", null, null, null, null)
            .takeIf { answers }
    }

    private fun form(repo: FakeRepository): NewBookmarkViewModel {
        val factory = object : ViewModelProvider.Factory {
            // The factory builds only this form.
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = bookmarkForm(
                repo,
                repo,
                main.testDispatcher,
                route = TasselRoute.AddBookmark(1),
                previewer = slowPage
            ) as T
        }
        return ViewModelProvider(screens, factory)[NewBookmarkViewModel::class.java]
            .also { pass(0) }
    }

    /** Lets [millis] pass, and the form follow. */
    private fun pass(millis: Long) {
        clock.advanceTimeBy(millis)
        repeat(3) {
            Snapshot.sendApplyNotifications()
            clock.runCurrent()
        }
    }

    /** Types [link]; the screen asks for its page once the person has stopped typing. */
    private fun NewBookmarkViewModel.type(link: String) {
        addressField.setTextAndPlaceCursorAtEnd(link)
        pass(0)
        fetchMetadataForUrl(link)
        pass(0)
    }

    // The fake keeps its rows in a StateFlow behind the Flow type.
    private fun FakeRepository.row(link: String = LINK): Bookmark? =
        (getAllBookmarks() as StateFlow<List<Bookmark>>).value.firstOrNull { it.rawUrl == link }

    @Test
    fun a_new_bookmark_is_stored_at_once_and_its_page_is_asked_for_once() {
        for (fetchedFor in listOf(0L, 1_000L)) {
            asked.clear()
            screens.clear()
            val repo = FakeRepository(emptyList())
            val form = form(repo)
            form.type(LINK)
            pass(fetchedFor)
            var closed = false

            form.saveBookmarkForm { closed = true }
            pass(0)

            assertTrue(closed)
            assertEquals(LINK to null, repo.row()?.let { it.url to it.title })
            // The person leaves the form; the page still fills in the bookmark.
            screens.clear()
            pass(PAGE_MS - fetchedFor)
            assertEquals("Title of a" to "Text of a", repo.row()?.let { it.title to it.desc })
            assertEquals(listOf(LINK), asked)
            assertEquals(listOf("Title of a"), repo.cloudSaves.map { it.title })
        }
    }

    @Test
    fun closing_the_form_right_after_the_tap_does_not_lose_the_bookmark() {
        val repo = FakeRepository(emptyList())
        val form = form(repo)
        form.addressField.setTextAndPlaceCursorAtEnd(LINK)
        pass(0)
        var closedByTheSave = false

        form.saveBookmarkForm { closedByTheSave = true }
        screens.clear()
        pass(PAGE_MS)

        assertEquals("Title of a", repo.row()?.title)
        assertEquals("the person is on another screen by now", false, closedByTheSave)
    }

    @Test
    fun a_page_that_is_in_already_is_stored_with_the_bookmark() {
        val repo = FakeRepository(emptyList())
        val form = form(repo)
        form.type(LINK)
        pass(PAGE_MS)
        assertEquals("Title of a", form.titleField.text.toString())
        form.titleField.setTextAndPlaceCursorAtEnd("Mine")
        pass(0)

        form.saveBookmarkForm()
        pass(0)

        assertEquals("Mine" to "Text of a", repo.row()?.let { it.title to it.desc })
        assertEquals(listOf(LINK), asked)
    }

    @Test
    fun a_page_that_gives_nothing_leaves_the_bookmark_and_a_later_save_tries_again() {
        val repo = FakeRepository(emptyList())
        answers = false
        val first = form(repo)
        first.type(LINK)
        first.saveBookmarkForm()
        pass(PAGE_MS)
        assertNull(repo.row()?.title)
        assertEquals("sent without its page", 1, repo.cloudSaves.size)
        screens.clear()

        answers = true
        val second = form(repo)
        second.type(LINK)
        second.saveBookmarkForm()
        pass(0)
        assertTrue(second.uiState.value.saveError is SaveError.LinkTaken)
        pass(PAGE_MS)

        assertEquals("Title of a", repo.row()?.title)
    }

    @Test
    fun the_title_of_a_page_goes_with_its_link() {
        val repo = FakeRepository(emptyList())
        val form = form(repo)
        form.type(LINK)
        pass(PAGE_MS)
        assertEquals("Title of a", form.titleField.text.toString())

        form.type(OTHER)
        assertEquals("", form.titleField.text.toString())
        pass(PAGE_MS)
        assertEquals("Title of b", form.titleField.text.toString())

        // Saved before the page of the link is asked for: the field still has the title of b.
        form.addressField.setTextAndPlaceCursorAtEnd(LINK)
        pass(0)
        form.saveBookmarkForm()
        pass(0)
        assertNull(repo.row()?.title)
        pass(PAGE_MS)
        assertEquals("Title of a", repo.row()?.title)
    }

    @Test
    fun a_typed_title_stays_with_another_link() {
        val form = form(FakeRepository(emptyList()))
        form.type(LINK)
        pass(PAGE_MS)
        form.titleField.setTextAndPlaceCursorAtEnd("Mine")
        pass(0)

        form.type(OTHER)
        pass(PAGE_MS)

        assertEquals("Mine", form.titleField.text.toString())
    }

    @Test
    fun a_slow_page_of_the_link_before_does_not_replace_the_newer_one() {
        val form = form(FakeRepository(emptyList()))
        form.type(LINK)
        pass(PAGE_MS - 1)
        form.type(OTHER)

        pass(1)
        assertEquals("", form.titleField.text.toString())
        assertTrue(form.uiState.value.isFetchingMetadata)
        pass(PAGE_MS)

        assertEquals("Title of b", form.titleField.text.toString())
        assertEquals(OTHER, form.bookmarkStateFlow.value?.rawUrl)
    }

    private companion object {
        const val PAGE_MS = 5_000L
        const val LINK = "https://slow.example/a"
        const val OTHER = "https://slow.example/b"
    }
}

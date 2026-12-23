package xyz.graphitenerd.tassel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import xyz.graphitenerd.tassel.service.bookmarkFromCloud
import xyz.graphitenerd.tassel.ui.bookmarkRowTitle

class CloudBookmarkMappingTest {

    @Test
    fun absent_fields_stay_null_and_the_row_falls_back_to_the_host() {
        val bookmark = bookmarkFromCloud(
            "7",
            mapOf("rawUrl" to "https://ardia.dev/notes", "title" to null, "url" to "")
        )!!

        assertNull(bookmark.title)
        assertNull(bookmark.url)
        assertNull(bookmark.desc)
        assertEquals(1L, bookmark.folderId)
        assertEquals(7L, bookmark.id)
        assertEquals("ardia.dev/notes", bookmarkRowTitle(bookmark).text)
    }

    @Test
    fun numbers_are_read_as_numbers_or_text() {
        val bookmark = bookmarkFromCloud(
            "8",
            mapOf("rawUrl" to "https://a.example", "folderId" to 4L, "creationDate" to "1700")
        )!!

        assertEquals(4L, bookmark.folderId)
        assertEquals(1700L, bookmark.creationDate)
    }

    @Test
    fun a_document_with_no_link_is_skipped() {
        assertNull(bookmarkFromCloud("9", mapOf("title" to "No link")))
        assertNull(bookmarkFromCloud("10", null))
    }
}

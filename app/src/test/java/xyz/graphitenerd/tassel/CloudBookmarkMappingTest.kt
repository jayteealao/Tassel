package xyz.graphitenerd.tassel

import com.google.firebase.firestore.util.CustomClassMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.service.bookmarkFromCloud
import xyz.graphitenerd.tassel.service.bookmarkToCloud
import xyz.graphitenerd.tassel.service.folderFromCloud
import xyz.graphitenerd.tassel.service.folderToCloud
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

    /** Earlier versions wrote a bookmark with Firestore's own mapping, and read the same names. */
    @Test
    fun a_document_has_the_fields_of_earlier_versions_and_reads_back_whole() {
        val bookmark = Bookmark(
            id = -11, rawUrl = "https://a.example", url = "https://a.example/", title = "A", desc = "B",
            imageUrl = "https://a.example/i.png", name = "Site", mediaType = "video", favIcon = "https://a.example/f.ico",
            folderId = 4, creationDate = 1_700, synced = true, isRead = true, isFavorite = true, openCount = 3,
            lastOpened = 1_800, changedAt = 1_900, savedAgainAt = 1_950, joined = true
        )

        assertEquals(
            CustomClassMapper.convertToPlainJavaTypes(bookmark) as Map<*, *> -
                setOf("openWaits", "cloudOf", "linkDownloaded"),
            bookmarkToCloud(bookmark)
        )
        assertEquals(bookmark, bookmarkFromCloud("-11", bookmarkToCloud(bookmark)))

        val folder =
            BookmarkFolder(id = 5, name = "Work", parentId = 1, synced = true)
        assertEquals(
            CustomClassMapper.convertToPlainJavaTypes(folder) as Map<*, *> - "synced" - "cloudOf",
            folderToCloud(folder)
        )
        assertEquals(folder, folderFromCloud("5", folderToCloud(folder)))
        assertNull(folderFromCloud("not a number", folderToCloud(folder)))
    }

    @Test
    fun a_document_with_no_link_is_skipped() {
        assertNull(bookmarkFromCloud("9", mapOf("title" to "No link")))
        assertNull(bookmarkFromCloud("10", null))
    }
}

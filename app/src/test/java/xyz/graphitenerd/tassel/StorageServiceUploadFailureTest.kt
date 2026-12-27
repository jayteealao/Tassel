package xyz.graphitenerd.tassel

import android.os.Looper.getMainLooper
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog
import xyz.graphitenerd.tassel.data.repository.SYNC_TAG
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.service.StorageServiceImpl

/** An upload that the cloud refuses leaves one line in the log, with nothing private in it. */
@RunWith(AndroidJUnit4::class)
class StorageServiceUploadFailureTest {

    @Test
    fun aRefusedBookmarkAndFolderAreLoggedByTheKindOfFailureOnly() {
        val firestore = mock(FirebaseFirestore::class.java, Answers.RETURNS_DEEP_STUBS)
        val refused = FirebaseFirestoreException("no access to UserData/ada", Code.PERMISSION_DENIED)
        `when`(
            firestore.collection(anyString()).document(anyString())
                .collection(anyString()).document(anyString()).set(any())
        ).thenReturn(Tasks.forException(refused))
        val service = StorageServiceImpl(firestore, CoroutineScope(Dispatchers.Unconfined))
        service.setUserId("ada")
        var stored = 0

        runBlocking {
            service.saveBookmark(Bookmark(id = 7, rawUrl = "https://ardia.dev/")) { stored++ }
            service.saveFolder(BookmarkFolder(id = 8, name = "Work", parentId = 1))
        }
        shadowOf(getMainLooper()).idle()

        val lines = ShadowLog.getLogsForTag(SYNC_TAG)
        assertEquals(
            listOf(
                "A bookmark did not reach the cloud: PERMISSION_DENIED",
                "A folder did not reach the cloud: PERMISSION_DENIED"
            ),
            lines.map { it.msg }
        )
        lines.forEach {
            assertEquals(Log.WARN, it.type)
            assertNull(it.throwable)
        }
        assertEquals(0, stored)
    }
}

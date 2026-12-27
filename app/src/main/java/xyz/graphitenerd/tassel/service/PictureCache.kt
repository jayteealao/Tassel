package xyz.graphitenerd.tassel.service

import android.content.Context
import android.util.Log
import coil3.SingletonImageLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The preview pictures and site icons that the phone keeps of the bookmarks that it showed. */
fun interface PictureCache {
    /** Removes all of them, from memory and storage. It never throws. */
    fun clear()
}

/** Those of the image loader that every screen uses. */
class CoilPictureCache @Inject constructor(
    @param:ApplicationContext private val context: Context
) : PictureCache {
    override fun clear() {
        try {
            val images = SingletonImageLoader.get(context)
            images.memoryCache?.clear()
            images.diskCache?.clear()
        } catch (e: Exception) {
            // The bookmarks are gone by then, and the sign-out has to go on.
            Log.w("Tassel", "The pictures were not removed: ${e.javaClass.simpleName}")
        }
    }
}

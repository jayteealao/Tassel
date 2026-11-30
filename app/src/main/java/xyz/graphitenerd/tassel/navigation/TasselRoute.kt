package xyz.graphitenerd.tassel.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import xyz.graphitenerd.tassel.ui.foldersheet.HOME_FOLDER_ID

/** Every place the app can show. Each entry of the back stack is one of these. */
@Serializable
sealed interface TasselRoute : NavKey {

    @Serializable
    data object Recents : TasselRoute

    /** One folder level; opening a subfolder pushes another. */
    @Serializable
    data class Folders(val folderId: Long = HOME_FOLDER_ID) : TasselRoute

    @Serializable
    data class SmartCollection(val collectionId: String) : TasselRoute

    /** A new bookmark, saved in [folderId] unless the person picks another folder. */
    @Serializable
    data class AddBookmark(val folderId: Long = HOME_FOLDER_ID) : TasselRoute

    @Serializable
    data class EditBookmark(val bookmarkId: Long) : TasselRoute

    @Serializable
    data object Settings : TasselRoute

    @Serializable
    data object Login : TasselRoute
}

/**
 * Saves and restores the back stack. Every route is registered by its serializer, so restoring
 * needs no lookup of classes by name.
 */
val tasselSavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(TasselRoute.Recents::class, TasselRoute.Recents.serializer())
            subclass(TasselRoute.Folders::class, TasselRoute.Folders.serializer())
            subclass(TasselRoute.SmartCollection::class, TasselRoute.SmartCollection.serializer())
            subclass(TasselRoute.AddBookmark::class, TasselRoute.AddBookmark.serializer())
            subclass(TasselRoute.EditBookmark::class, TasselRoute.EditBookmark.serializer())
            subclass(TasselRoute.Settings::class, TasselRoute.Settings.serializer())
            subclass(TasselRoute.Login::class, TasselRoute.Login.serializer())
        }
    }
}

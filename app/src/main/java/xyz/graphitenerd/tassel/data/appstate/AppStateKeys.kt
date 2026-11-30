package xyz.graphitenerd.tassel.data.appstate

import androidx.appstate.datastore.PersistToDataStore
import androidx.appstate.statestore.StateStoreKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import xyz.graphitenerd.tassel.ui.foldersheet.HOME_FOLDER_ID

/** How the app picks light or dark colours. */
@Serializable
enum class ThemeChoice { SYSTEM, LIGHT, DARK }

/** How wide windows show the main navigation. */
@Serializable
enum class WideNavForm { BOTTOM_BAR, RAIL }

/*
 * App-wide state, kept across process death in the app state file.
 *
 * Each key's `name` is the name its value is stored under. Names never change: a renamed key
 * loses the value people saved under the old name.
 */

/** The theme the person chose in Settings; System by default. */
@Serializable
object ThemeChoiceKey :
    StateStoreKey<ThemeChoice>(
        ThemeChoice.SYSTEM
    ),
    PersistToDataStore<ThemeChoice> {
    override val name: String = "theme_choice"
    override val serializer = ThemeChoice.serializer()
}

/** The folder a bookmark was last saved in; Home by default. */
@Serializable
object LastFolderKey : StateStoreKey<Long>(HOME_FOLDER_ID), PersistToDataStore<Long> {
    override val name: String = "last_folder_id"
    override val serializer = Long.serializer()
}

/** The navigation form of wide windows; the bottom bar by default. */
@Serializable
object WideNavFormKey :
    StateStoreKey<WideNavForm>(
        WideNavForm.BOTTOM_BAR
    ),
    PersistToDataStore<WideNavForm> {
    override val name: String = "wide_nav_form"
    override val serializer = WideNavForm.serializer()
}

/** Every key that is kept across process death. Each must be registered before the sync starts. */
val PERSISTED_APP_STATE_KEYS: List<StateStoreKey<*>> =
    listOf(ThemeChoiceKey, LastFolderKey, WideNavFormKey)

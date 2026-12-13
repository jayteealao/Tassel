package xyz.graphitenerd.tassel.data.appstate

import androidx.appstate.statestore.StateStore
import androidx.compose.runtime.State
import javax.inject.Inject
import javax.inject.Singleton

/** How wide windows show the main navigation, as the person chose in Settings; kept in the app-wide store. */
@Singleton
class NavigationSettings @Inject constructor(private val stateStore: StateStore) {
    val wideNavForm: State<WideNavForm> = stateStore.getState(WideNavFormKey)

    fun choose(form: WideNavForm) {
        stateStore.setState(WideNavFormKey, form)
    }
}

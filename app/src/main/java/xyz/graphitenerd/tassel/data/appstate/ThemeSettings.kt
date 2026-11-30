package xyz.graphitenerd.tassel.data.appstate

import androidx.appstate.statestore.StateStore
import androidx.compose.runtime.State
import javax.inject.Inject
import javax.inject.Singleton
import xyz.graphitenerd.tassel.ui.theme.NightModeApplier

/** The theme the person chose in Settings → Appearance, kept in the app-wide store. */
@Singleton
class ThemeSettings @Inject constructor(
    private val stateStore: StateStore,
    private val nightModeApplier: NightModeApplier
) {
    val choice: State<ThemeChoice> = stateStore.getState(ThemeChoiceKey)

    /** Keeps [choice] and applies it at once. */
    fun choose(choice: ThemeChoice) {
        stateStore.setState(ThemeChoiceKey, choice)
        nightModeApplier.apply(choice)
    }

    /** Applies the stored choice to the platform; called once when the app starts. */
    fun applyStoredNightMode() {
        nightModeApplier.apply(choice.value)
    }
}

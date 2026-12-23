package xyz.graphitenerd.tassel.data.appstate

/** Tells the platform which night mode the app uses, so windows the system draws follow it. */
fun interface NightModeApplier {
    fun apply(choice: ThemeChoice)
}

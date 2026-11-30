package xyz.graphitenerd.tassel.di

import android.content.Context
import androidx.appstate.statestore.StateStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import xyz.graphitenerd.tassel.data.appstate.AppStateSync
import xyz.graphitenerd.tassel.data.appstate.NightModeApplier
import xyz.graphitenerd.tassel.ui.theme.PlatformNightMode

@InstallIn(SingletonComponent::class)
@Module
object AppStateModule {

    @Singleton
    @Provides
    fun provideStateStore(): StateStore = StateStore()

    @Singleton
    @Provides
    fun provideAppStateSync(
        stateStore: StateStore,
        @ApplicationContext context: Context,
        appScope: CoroutineScope
    ): AppStateSync =
        AppStateSync(stateStore, File(context.filesDir, "app_state.json").path, appScope)

    @Provides
    fun provideNightModeApplier(@ApplicationContext context: Context): NightModeApplier =
        PlatformNightMode(context)
}

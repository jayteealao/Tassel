package xyz.graphitenerd.tassel.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@InstallIn(SingletonComponent::class)
@Module
object CoroutineModule {

    @Singleton
    @Provides
    fun providesTasselDispatcherIO(): CoroutineDispatcher {
        return Dispatchers.IO
    }

    @Singleton
    @Provides
    fun providesCoroutineScope(coroutineDispatcher: CoroutineDispatcher): CoroutineScope {
        // A failure in one background job is logged and leaves the others, and the app, running.
        val handler = CoroutineExceptionHandler { _, e -> Log.e("Tassel", "Background work failed", e) }
        return CoroutineScope(SupervisorJob() + coroutineDispatcher + handler)
    }
}
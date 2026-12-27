package xyz.graphitenerd.tassel.di

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.BookmarkDao
import xyz.graphitenerd.tassel.data.FolderDao
import xyz.graphitenerd.tassel.model.HOME_FOLDER_ID

@InstallIn(SingletonComponent::class)
@Module
class DatabaseModule {

    @Singleton
    @Provides
    fun provideAppDatabase(
        @ApplicationContext context: Context,
        dispatcher: CoroutineDispatcher
    ): AppDatabase = appDatabase(context, dispatcher, BundledSQLiteDriver())

    /** The database of the app; tests on a computer give a [driver] that runs there. */
    internal fun appDatabase(
        context: Context,
        dispatcher: CoroutineDispatcher,
        driver: SQLiteDriver
    ): AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        "AppDatabase"
    )
        .setDriver(driver)
        .setQueryCoroutineContext(dispatcher)
        .addCallback(
            object : RoomDatabase.Callback() {
                override suspend fun onCreate(connection: SQLiteConnection) {
                    connection.execSQL("INSERT INTO bookmark_folder (id, name, parentId) VALUES ($HOME_FOLDER_ID, 'home', NULL)")
                }
            }
        ).build()

    @Provides
    fun provideBookmarkDao(appDatabase: AppDatabase): BookmarkDao = appDatabase.bookmarkDao()

    @Provides
    fun provideFolderDao(appDatabase: AppDatabase): FolderDao = appDatabase.folderDao()
}

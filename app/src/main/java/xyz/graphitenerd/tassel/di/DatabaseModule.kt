package xyz.graphitenerd.tassel.di

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.BookmarkDao
import xyz.graphitenerd.tassel.data.FolderDao
import javax.inject.Singleton

@InstallIn(SingletonComponent::class)
@Module
class DatabaseModule {

    @Singleton
    @Provides
    fun provideAppDatabase(
        @ApplicationContext context: Context,
        dispatcher: CoroutineDispatcher
    ): AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        "AppDatabase"
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(dispatcher)
        .addCallback(
            object : RoomDatabase.Callback() {
                override suspend fun onCreate(connection: SQLiteConnection) {
                    connection.execSQL("INSERT INTO bookmark_folder VALUES (1, 'home', NULL)")
                }
            }
        ).build()

    @Provides
    fun provideBookmarkDao(appDatabase: AppDatabase): BookmarkDao {
        return appDatabase.bookmarkDao()
    }

    @Provides
    fun provideFolderDao(appDatabase: AppDatabase): FolderDao = appDatabase.folderDao()
}

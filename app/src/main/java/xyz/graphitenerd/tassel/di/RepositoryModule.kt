package xyz.graphitenerd.tassel.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository

/** Lets screens ask for the repository interfaces, so tests can hand them an in-memory fake. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun folders(impl: FolderRepository): IFolderRepository

    @Binds
    abstract fun bookmarks(impl: BookmarkRepository): IBookmarkRepository
}

package xyz.graphitenerd.tassel.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.AccountServiceImpl
import xyz.graphitenerd.tassel.service.CoilPictureCache
import xyz.graphitenerd.tassel.service.CredentialManagerTokenSource
import xyz.graphitenerd.tassel.service.GoogleIdTokenSource
import xyz.graphitenerd.tassel.service.PictureCache
import xyz.graphitenerd.tassel.service.StorageService
import xyz.graphitenerd.tassel.service.StorageServiceImpl

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {
    @Binds
    abstract fun provideAccountService(impl: AccountServiceImpl): AccountService

    @Binds
    abstract fun provideStorageService(impl: StorageServiceImpl): StorageService

    @Binds
    abstract fun providePictureCache(impl: CoilPictureCache): PictureCache

    @Binds
    abstract fun provideGoogleIdTokenSource(
        impl: CredentialManagerTokenSource
    ): GoogleIdTokenSource
}



package xyz.graphitenerd.tassel.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import xyz.graphitenerd.tassel.screens.share.LinkPreviewer
import xyz.graphitenerd.tassel.screens.share.UnfurlLinkPreviewer

/** Lets the share card and the form of Add ask for a [LinkPreviewer], so tests can hand it a fake. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PreviewModule {
    @Binds
    abstract fun previewer(impl: UnfurlLinkPreviewer): LinkPreviewer
}

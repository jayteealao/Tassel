package xyz.graphitenerd.tassel

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import dagger.hilt.android.HiltAndroidApp
import xyz.graphitenerd.tassel.data.appstate.AppStateSync
import javax.inject.Inject

@HiltAndroidApp
class MainApplication :
    Application(),
    SingletonImageLoader.Factory {

    @Inject
    lateinit var appStateSync: AppStateSync

    override fun onCreate() {
        super.onCreate()
        appStateSync.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(true)
            .components {
                add(SvgDecoder.Factory())
            }.build()
}

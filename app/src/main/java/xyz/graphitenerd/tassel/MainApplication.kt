package xyz.graphitenerd.tassel

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import xyz.graphitenerd.tassel.data.appstate.AppStateSync
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings

@HiltAndroidApp
class MainApplication :
    Application(),
    SingletonImageLoader.Factory {

    @Inject
    lateinit var appStateSync: AppStateSync

    @Inject
    lateinit var themeSettings: ThemeSettings

    override fun onCreate() {
        super.onCreate()
        appStateSync.start()
        themeSettings.applyStoredNightMode()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(true)
            .components {
                add(SvgDecoder.Factory())
            }.build()
}

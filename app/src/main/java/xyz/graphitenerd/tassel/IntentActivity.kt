package xyz.graphitenerd.tassel

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings
import xyz.graphitenerd.tassel.screens.share.SHARE_IDLE_CLOSE_MS
import xyz.graphitenerd.tassel.screens.share.ShareSheet
import xyz.graphitenerd.tassel.screens.share.ShareViewModel
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.resolveDarkTheme

/**
 * Saves a link shared from another app (or opened with Tassel) and confirms it on the share
 * card over that app. The card closes when the person leaves, taps outside it, or after a
 * quiet pause.
 */
@AndroidEntryPoint
class IntentActivity : ComponentActivity() {

    @Inject
    lateinit var themeSettings: ThemeSettings

    private val vm: ShareViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        vm.start(intent?.getStringExtra(Intent.EXTRA_TEXT), intent?.dataString)

        setContent {
            // The chosen theme is in the store before the first frame (the app seeds it at start).
            TasselTheme(
                darkTheme = resolveDarkTheme(themeSettings.choice.value, isSystemInDarkTheme())
            ) {
                ShareSheet(vm = vm, idleCloseMillis = idleCloseMillis(), onClosed = ::finish)
            }
        }
    }

    /** The person left: the card closes, and the saved link stays saved. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            vm.close()
            finish()
        }
    }

    /** The idle pause, lengthened by the system's "Time to take action" setting. */
    private fun idleCloseMillis(): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return SHARE_IDLE_CLOSE_MS
        val accessibility = getSystemService(AccessibilityManager::class.java)
            ?: return SHARE_IDLE_CLOSE_MS
        return accessibility.getRecommendedTimeoutMillis(
            SHARE_IDLE_CLOSE_MS.toInt(),
            AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS
        ).toLong()
    }
}

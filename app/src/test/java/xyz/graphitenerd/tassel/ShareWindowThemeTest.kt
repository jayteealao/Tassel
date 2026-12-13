package xyz.graphitenerd.tassel

import android.os.Build
import android.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The share card's window covers the whole screen: a floating window is sized like a dialog, so
 * its scrim would cover only a band of the app behind and the card would be narrower than the
 * gutter of the approved screen.
 */
@RunWith(AndroidJUnit4::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ShareWindowThemeTest {

    @Test
    fun the_share_window_is_full_screen_and_see_through() {
        val context = ContextThemeWrapper(
            ApplicationProvider.getApplicationContext(),
            R.style.Theme_Tassel_Transparent_NoActionBar
        )
        val attrs = context.obtainStyledAttributes(
            intArrayOf(android.R.attr.windowIsFloating, android.R.attr.windowIsTranslucent)
        )
        try {
            assertFalse("the share window must not float", attrs.getBoolean(0, true))
            assertTrue("the share window must stay see-through", attrs.getBoolean(1, false))
        } finally {
            attrs.recycle()
        }
    }
}

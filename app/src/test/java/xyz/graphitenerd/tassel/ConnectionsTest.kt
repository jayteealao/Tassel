package xyz.graphitenerd.tassel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import xyz.graphitenerd.tassel.service.connections

/** The signal that sends what waits: once for each time that the internet is there again. */
@RunWith(AndroidJUnit4::class)
class ConnectionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = shadowOf(context.getSystemService(ConnectivityManager::class.java))

    @Test
    fun it_emits_when_the_internet_comes_back_and_not_at_each_change_of_the_network() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        var count = 0
        scope.launch { connections(context).collect { count++ } }
        val callback = manager.networkCallbacks.single()
        val network = ShadowNetwork.newInstance(1)
        val joining = ShadowNetworkCapabilities.newInstance()
        val online = ShadowNetworkCapabilities.newInstance()
        shadowOf(online).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        callback.onCapabilitiesChanged(network, joining)
        assertEquals(0, count)
        repeat(3) { callback.onCapabilitiesChanged(network, online) }
        assertEquals(1, count)
        callback.onLost(network)
        callback.onCapabilitiesChanged(network, online)
        assertEquals(2, count)

        scope.cancel()
        assertTrue(manager.networkCallbacks.isEmpty())
    }
}

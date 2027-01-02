package com.novelrealm.mobile.core.designsystem.connectivity

import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork

/** The app watches the network from a screen and, as the queue of its posts does, for as long as it runs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NetworkAvailabilityTest {
    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val phone = shadowOf(context.getSystemService(ConnectivityManager::class.java))
    private val wifi = ShadowNetwork.newInstance(1)
    private val mobile = ShadowNetwork.newInstance(2)
    private val queue = mutableListOf<Boolean>()
    private var screen: Boolean? = null

    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    @Before
    fun openTheAppOnWifi() {
        // The tests tell every change themselves, as a phone that holds the app back leaves some of them out.
        phone.setNetworkCallbacksEnabled(false)
        phone.setDefaultNetworkActive(true)
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        compose.setContent {
            LaunchedEffect(Unit) { networkChanges(context).collect(queue::add) }
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { screen = networkAvailable() }
        }

        tell { arrived(wifi, blocked = false) }
    }

    @Test
    fun aNetworkChangedWhileAndroidHeldTheAppBackIsUsedOnceItLetsGo() {
        leave()
        tell { onBlockedStatusChanged(wifi, true) }
        tell { onLost(wifi) }
        tell { arrived(mobile, blocked = true) }

        back()
        assertEquals("held back", false, screen)

        phone.setDefaultNetworkActive(true)
        tell { onBlockedStatusChanged(mobile, false) }

        assertEquals(true, screen)
        assertEquals(listOf(true, false, true), queue)
    }

    @Test
    fun theScreenReadsTheNetworkAgainWhenAndroidToldNothing() {
        leave()
        tell { onLost(wifi) }
        phone.setDefaultNetworkActive(true)

        back()

        assertEquals(true, screen)
    }

    @Test
    fun aReturnWhileAndroidStillHoldsTheAppBackDoesNotSayOffline() {
        leave()
        back()

        assertEquals(true, screen)
    }

    @Test
    fun theAppIsOfflineOnceItsLastNetworkIsLost() {
        tell { arrived(mobile, blocked = false) }
        tell { onLost(wifi) }
        assertEquals("on the mobile network", true, screen)

        tell { onLost(mobile) }
        assertEquals(false, screen)
    }

    private fun leave() = compose.runOnIdle {
        phone.setDefaultNetworkActive(false)
        owner.lifecycle.currentState = Lifecycle.State.CREATED
    }

    private fun back() {
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.waitForIdle()
    }

    private fun tell(change: ConnectivityManager.NetworkCallback.() -> Unit) {
        compose.runOnIdle { phone.networkCallbacks.single().change() }
        compose.waitForIdle()
    }

    private fun ConnectivityManager.NetworkCallback.arrived(network: Network, blocked: Boolean) {
        onAvailable(network)
        onBlockedStatusChanged(network, blocked)
    }
}

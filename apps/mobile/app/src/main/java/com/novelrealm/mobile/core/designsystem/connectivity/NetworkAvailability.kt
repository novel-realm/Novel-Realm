package com.novelrealm.mobile.core.designsystem.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

private object NetworkAvailability {
    var online by mutableStateOf(true)
        private set
    private var readers = 0
    private var service: ConnectivityManager? = null
    private var callback: UsableNetwork? = null

    fun start(manager: ConnectivityManager) {
        // Null also while Android holds the app back, so only the first read and the callback may say offline.
        val usable = manager.activeNetwork != null

        if (readers++ == 0) {
            online = usable
            service = manager
            callback = UsableNetwork { online = it }.also {
                manager.registerDefaultNetworkCallback(it, Handler(Looper.getMainLooper()))
            }
        } else if (usable) {
            online = true
        }
    }

    fun stop() {
        if (--readers == 0) {
            callback?.let { service?.unregisterNetworkCallback(it) }
            callback = null
            service = null
        }
    }
}

/**
 * Tells whether the app may use the default network of the phone. Android blocks it for an app away from the screen, to
 * spare the battery, and a phone that changes network meanwhile tells of its release by the blocked status alone.
 */
private class UsableNetwork(private val tell: (Boolean) -> Unit) : ConnectivityManager.NetworkCallback() {
    private var current: Network? = null
    private var held = false

    override fun onAvailable(network: Network) {
        current = network
        tell(!held)
    }

    override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
        held = blocked
        tell(current != null && !blocked)
    }

    override fun onLost(network: Network) {
        if (network != current) return

        current = null
        tell(false)
    }
}

@Composable
internal fun networkAvailable(): Boolean {
    val manager = LocalContext.current.applicationContext.getSystemService(ConnectivityManager::class.java)
        ?: return true
    LifecycleStartEffect(manager) {
        NetworkAvailability.start(manager)
        onStopOrDispose { NetworkAvailability.stop() }
    }

    return NetworkAvailability.online
}

/** The same connection changes for deliveries that outlive the visible screen. */
internal fun networkChanges(context: Context): Flow<Boolean> = flow {
    val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        ?: return@flow emit(true)

    NetworkAvailability.start(manager)

    try {
        emitAll(snapshotFlow { NetworkAvailability.online })
    } finally {
        NetworkAvailability.stop()
    }
}.flowOn(Dispatchers.Main.immediate)

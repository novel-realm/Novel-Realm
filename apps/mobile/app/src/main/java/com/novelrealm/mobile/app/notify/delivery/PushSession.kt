package com.novelrealm.mobile.app.notify.delivery

import com.novelrealm.mobile.core.data.notification.DeviceChannels
import com.novelrealm.mobile.core.data.notification.PushDeviceRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The token of this phone follows the session. Each start of the app and each sign-in tell the server the token and
 * the channels the user left on; each end of the session, a sign-out as a 401, deletes the token. [onSessionChange]
 * hands the same moments to what else follows the session: the polling, the shade.
 */
class PushSession(
    private val session: SessionStore,
    private val devices: PushDeviceRepository,
    private val channels: () -> DeviceChannels,
    private val onSessionChange: (signedIn: Boolean) -> Unit,
    private val prepare: suspend () -> Unit,
) {

    fun start(scope: CoroutineScope): Job = scope.launch {
        var previous = session.account.value
        var registration: Job? = null

        session.account.collect { account ->
            registration?.cancel()

            if (account == null || previous != null && previous != account) {
                onSessionChange(false)
                devices.forget()
            }

            previous = account

            if (account != null) {
                onSessionChange(true)
                registration = launch { register() }
            }
        }
    }

    private suspend fun register(onlyIfChanged: Boolean = false) {
        val account = session.account.value ?: return

        prepare()

        if (account == session.account.value) devices.register(channels(), onlyIfChanged)
    }

    /** Firebase gave this install a new token, which the server must know to reach it. */
    suspend fun onNewToken() {
        register()
    }

    /** Back in the app, perhaps from the settings of Android: the server learns of a channel the user turned off. */
    suspend fun onAppVisible() {
        register(onlyIfChanged = true)
    }
}

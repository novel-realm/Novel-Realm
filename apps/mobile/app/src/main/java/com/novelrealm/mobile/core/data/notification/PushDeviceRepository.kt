package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.api.PushDeviceApi
import com.novelrealm.client.model.PushDeviceRemovalRequest
import com.novelrealm.client.model.PushDeviceRequest
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import java.util.UUID

sealed interface PushRegistration {
    data object Registered : PushRegistration
    data object Unsupported : PushRegistration
    data class Failed(val error: ApiResult.Error) : PushRegistration
}

/**
 * What the user let through in the settings of Android: the notifications of the app as a whole, and each of its
 * channels. The server skips a phone that would show nothing, rather than spend a push on it.
 */
data class DeviceChannels(
    val notificationsEnabled: Boolean,
    val social: Boolean,
    val reactions: Boolean,
    val direct: Boolean = true,
    val disabledKinds: Set<String> = emptySet(),
)

/** This phone as the server knows it, to send it the push notifications of the signed-in account. */
class PushDeviceRepository(
    private val pushDeviceApi: PushDeviceApi,
    private val tokens: PushTokenSource,
    private val store: PushStore,
    private val appVersion: String,
    private val syncDeviceId: () -> String? = { null },
) {

    /**
     * Tells the server the token of this phone and the [channels] the user left on. [onlyIfChanged] skips the call
     * when the server was last told the same: a return to the app checks the settings that way, at no cost.
     */
    suspend fun register(channels: DeviceChannels, onlyIfChanged: Boolean = false): PushRegistration {
        val token = tokens.token()

        return when {
            token == null -> PushRegistration.Unsupported
            onlyIfChanged && store.isRegistered(token, channels) -> PushRegistration.Registered
            else -> when (val result = send(token, channels)) {
                is ApiResult.Success -> PushRegistration.Registered
                is ApiResult.Error -> PushRegistration.Failed(result)
            }
        }
    }

    /** Before a sign-out, while the session still authenticates the call; best effort, the sign-out goes on anyway. */
    suspend fun unregister() {
        val token = store.registeredToken() ?: return

        safeApiCall { pushDeviceApi.remove(PushDeviceRemovalRequest(token)) }
    }

    /**
     * Once the session ended, on a 401 too, where the server could not be told: the token itself is deleted, so that
     * the server reaches nothing with it, and what the session kept on the phone goes.
     */
    suspend fun forget() {
        val hadToken = store.registeredToken() != null

        store.clear()

        if (hadToken) tokens.delete()
    }

    private suspend fun send(token: String, channels: DeviceChannels): ApiResult<Unit> {
        val request = PushDeviceRequest(
            notificationsEnabled = channels.notificationsEnabled,
            reactionsEnabled = channels.reactions,
            socialEnabled = channels.social,
            directEnabled = channels.direct,
            disabledKinds = channels.disabledKinds.sorted().joinToString(","),
            token = token,
            appVersion = appVersion,
            syncDeviceId = syncDeviceId()?.let(UUID::fromString),
        )

        val result = safeApiCall { pushDeviceApi.register(request) }

        if (result is ApiResult.Success) store.saveRegistration(token, channels)

        return result
    }
}

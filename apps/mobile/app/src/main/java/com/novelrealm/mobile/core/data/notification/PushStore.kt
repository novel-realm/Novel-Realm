package com.novelrealm.mobile.core.data.notification

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val FILE_NAME = "novelrealm_push"
private const val KEY_SEQ = "highest_seq"
private const val KEY_TOKEN = "registered_token"
private const val KEY_CHANNELS = "registered_channels"

// Not the former "permission_asked", which was set before the member saw the request.
private const val KEY_PERMISSION_ANSWERED = "permission_answered"
private const val NO_SEQ = -1L

/**
 * What the push notifications keep on the phone for the session: the highest seq of the notifications the app has
 * seen, from which the catch-up asks what it missed; the token the server knows this phone by, with the channels it
 * was last told; and whether the permission to notify was answered. Everything goes when the session ends, so that the
 * next account starts afresh.
 */
class PushStore internal constructor(private val storage: SharedPreferences) {

    constructor(context: Context) : this(context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE))

    private val mutableHighestSeq = MutableStateFlow(storage.getLong(KEY_SEQ, NO_SEQ).takeIf { it != NO_SEQ })

    /** Null until this session establishes its starting point. Only ordered delivery advances it. */
    val highestSeq: StateFlow<Long?> = mutableHighestSeq.asStateFlow()

    private val mutablePermissionAnswered = MutableStateFlow(storage.getBoolean(KEY_PERMISSION_ANSWERED, false))
    val permissionAnswered: StateFlow<Boolean> = mutablePermissionAnswered.asStateFlow()

    /** A hint that arrived during the initial request takes precedence over that request's snapshot. */
    @Synchronized
    fun startInbox(after: Long) {
        if (mutableHighestSeq.value == null) recordSeq(after)
    }

    /** Keeps the last processed sequence even when a worker is retried. */
    @Synchronized
    fun recordSeq(seq: Long) {
        if (seq <= (mutableHighestSeq.value ?: NO_SEQ)) return

        storage.edit { putLong(KEY_SEQ, seq) }
        mutableHighestSeq.value = seq
    }

    /** A late push may predate the first snapshot. Only its own conversation can start earlier, until shown. */
    @Synchronized
    fun startDirect(account: Long, after: Long, conversation: Long? = null) {
        val baseline = "dm-start:$account"
        val key = if (conversation == null) baseline else "dm:$account:$conversation"

        if (!storage.contains(key)) storage.edit { putLong(key, minOf(after, storage.getLong(baseline, after))) }
    }

    /** A dismissed conversation stays quiet. Neither text nor the name of the sender is kept here. */
    fun lastDirect(account: Long, conversation: Long): Long =
        storage.getLong("dm:$account:$conversation", storage.getLong("dm-start:$account", 0))

    @Synchronized
    fun recordDirect(account: Long, conversation: Long, message: Long) {
        val key = "dm:$account:$conversation"

        if (message > storage.getLong(key, 0L)) {
            storage.edit { putLong(key, maxOf(message, lastDirect(account, conversation))) }
        }
    }

    fun registeredToken(): String? = storage.getString(KEY_TOKEN, null)

    /** Whether the server was last told this very [token] with these very [channels]. */
    fun isRegistered(token: String, channels: DeviceChannels): Boolean =
        registeredToken() == token && storage.getString(KEY_CHANNELS, null) == channels.toString()

    fun saveRegistration(token: String, channels: DeviceChannels) {
        storage.edit {
            putString(KEY_TOKEN, token)
            putString(KEY_CHANNELS, channels.toString())
        }
    }

    fun markPermissionAnswered() {
        storage.edit { putBoolean(KEY_PERMISSION_ANSWERED, true) }
        mutablePermissionAnswered.value = true
    }

    @Synchronized
    fun clear() {
        storage.edit { clear() }
        mutableHighestSeq.value = null
        mutablePermissionAnswered.value = false
    }
}

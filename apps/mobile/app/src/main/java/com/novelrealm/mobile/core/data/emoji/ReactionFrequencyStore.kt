package com.novelrealm.mobile.core.data.emoji

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.data.session.adoptFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val FILE_NAME = "reaction_frequency"
private const val KEY_FREQUENCY = "frequency"

/**
 * What the device knows of the reader's emoji: how much each is used, the skin tone chosen for each emoji that has
 * them, and when the ranking of the server was last merged.
 */
@Serializable
data class ReactionFrequency(
    val entries: Map<String, FrecencyEntry> = emptyMap(),
    val tones: Map<String, String> = emptyMap(),
    val syncedAt: Long = 0L,
)

/**
 * The reader's emoji habits, kept on the device so that the quick bar is personal from the first reaction. They belong
 * to the account, as the ranking the server makes of its reactions: each account keeps its own, which the next member
 * of the phone never sees and which comes back with its account.
 */
class ReactionFrequencyStore internal constructor(private val storage: SharedPreferences) : SessionScoped {

    constructor(context: Context) : this(context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE))

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var key: String? = null

    private val mutableFrequency = MutableStateFlow(ReactionFrequency())
    val frequency: StateFlow<ReactionFrequency> = mutableFrequency.asStateFlow()

    /** Signed out, the change lasts until the session ends and is never written. */
    fun update(transform: (ReactionFrequency) -> ReactionFrequency) {
        synchronized(lock) {
            mutableFrequency.update(transform)

            val stored = json.encodeToString(ReactionFrequency.serializer(), frequency.value)

            key?.let { storage.edit { putString(it, stored) } }
        }
    }

    override fun onSessionStarted(account: AccountKey) {
        synchronized(lock) {
            storage.adoptFor(account, KEY_FREQUENCY, ::keyOf)
            key = keyOf(account.name)
            mutableFrequency.value = read(keyOf(account.name))
        }
    }

    override fun onSessionEnded() {
        synchronized(lock) {
            key = null
            mutableFrequency.value = ReactionFrequency()
        }
    }

    fun forget(accountId: Long) {
        synchronized(lock) { storage.edit { remove(keyOf(accountId.toString())) } }
    }

    // A value unreadable after a change of format starts a new history rather than break the reactions.
    private fun read(key: String): ReactionFrequency {
        val stored = storage.getString(key, null) ?: return ReactionFrequency()

        return runCatching { json.decodeFromString(ReactionFrequency.serializer(), stored) }
            .getOrDefault(ReactionFrequency())
    }

    private fun keyOf(account: String) = "$KEY_FREQUENCY.$account"
}

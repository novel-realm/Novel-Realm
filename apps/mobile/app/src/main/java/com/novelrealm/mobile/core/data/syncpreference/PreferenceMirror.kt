package com.novelrealm.mobile.core.data.syncpreference

import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.mobile.core.data.sync.SyncedPreferenceRepository
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.account.SettingsFiles
import com.novelrealm.mobile.core.preference.account.put
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Carries the synced preferences between the file of each profile and its `synced_preference` table: a change the
 * member makes goes, stamped, into the table for the sync, and a value the sync brought from another device goes from
 * the table into the file. A value of the file is never deleted: a profile whose table holds none leaves it as it is.
 */
class PreferenceMirror(
    private val files: SettingsFiles,
    private val handler: DatabaseHandler,
    private val scope: CoroutineScope,
) {

    private val repository = SyncedPreferenceRepository(handler)

    private val pending = ConcurrentHashMap<ProfileKey, ProfileChanges>()

    private fun changes(profile: ProfileKey) = pending.computeIfAbsent(profile) { ProfileChanges(it) }

    fun start() {
        scope.launch {
            handler.sessions.collectLatest { session ->
                if (session != null) handler.onProfileOpen { profile -> changes(profile).mirror() }
            }
        }
    }

    internal fun record(profile: ProfileKey, writes: Map<String, PreferenceWrite>) = changes(profile).record(writes)

    fun forget(profile: ProfileKey) {
        pending.remove(profile)?.clear()
    }

    private inner class ProfileChanges(private val profile: ProfileKey) {
        private val edits = MutableStateFlow(emptyMap<String, String>())

        /** Read the latest batch after each write, even if another edit arrived before the observer could restart. */
        suspend fun mirror() {
            while (currentCoroutineContext().isActive) {
                val batch = edits.value

                if (batch.isEmpty()) {
                    pullUntilEdited()
                } else {
                    repository.setAll(batch)
                    edits.update { now -> now.filter { (key, value) -> batch[key] != value } }
                }
            }
        }

        /** Stop the old query on the first local change. Resume from a fresh snapshot after the write. */
        private suspend fun pullUntilEdited() = coroutineScope {
            val observer = launch { pull() }

            edits.first { it.isNotEmpty() }
            observer.cancel()
        }

        private suspend fun pull() {
            handler.subscribeToList { sync_statusQueries.getPulledPreferences() }.collect { rows ->
                val values = decodedSettings(rows.associate { it.key to it.value_ })

                synchronized(this) {
                    if (edits.value.isEmpty()) files.of(profile).take(values)
                }
            }
        }

        /** Publish the whole edit at once and keep the latest value per key until this profile can write it. */
        @Synchronized
        fun record(writes: Map<String, PreferenceWrite>) {
            val file = files.of(profile)

            file.edit { writes.values.forEach { write -> write() } }

            val saved = file.all
            val values = writes.keys.mapNotNull { key ->
                val kind = SyncedPreferenceKey.of(key)?.kind ?: return@mapNotNull null

                saved[key]?.let { encodedSetting(kind, it) }?.let { key to it }
            }

            edits.value += values
        }

        fun clear() {
            edits.value = emptyMap()
        }
    }

    private fun SharedPreferences.take(values: Map<String, Any>) {
        val changed = all.let { held -> values.filter { (key, value) -> held[key] != value } }

        if (changed.isNotEmpty()) edit { changed.forEach { (key, value) -> put(key, value) } }
    }
}

/** The JSON value of a preference as the server keeps it, of the type its [kind] says. */
internal fun encodedSetting(kind: SyncedPreferenceKey.Kind, raw: Any): String? = when (kind) {
    SyncedPreferenceKey.Kind.BOOLEAN -> (raw as? Boolean)?.let(::JsonPrimitive)
    SyncedPreferenceKey.Kind.INT, SyncedPreferenceKey.Kind.LONG -> (raw as? Number)?.toLong()?.let(::JsonPrimitive)
    SyncedPreferenceKey.Kind.FLOAT -> (raw as? Number)?.toFloat()?.let(::JsonPrimitive)
    SyncedPreferenceKey.Kind.STRING -> (raw as? String)?.let(::JsonPrimitive)
}?.toString()

/** The values a file keeps for [rows], JSON values by key; a key or a value this version does not know is left out. */
internal fun decodedSettings(rows: Map<String, String>): Map<String, Any> = rows.mapNotNull { (key, value) ->
    SyncedPreferenceKey.of(key)?.let { decodedSetting(it.kind, value) }?.let { key to it }
}.toMap()

private fun decodedSetting(kind: SyncedPreferenceKey.Kind, value: String): Any? {
    val primitive = runCatching { Json.parseToJsonElement(value).jsonPrimitive }.getOrNull() ?: return null

    return when (kind) {
        SyncedPreferenceKey.Kind.BOOLEAN -> primitive.booleanOrNull
        SyncedPreferenceKey.Kind.INT -> primitive.intOrNull
        SyncedPreferenceKey.Kind.LONG -> primitive.longOrNull
        SyncedPreferenceKey.Kind.FLOAT -> primitive.floatOrNull
        SyncedPreferenceKey.Kind.STRING -> primitive.takeIf { it.isString }?.content
    }
}

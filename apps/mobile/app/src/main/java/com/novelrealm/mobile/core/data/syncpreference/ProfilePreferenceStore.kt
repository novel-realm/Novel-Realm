package com.novelrealm.mobile.core.data.syncpreference

import android.content.SharedPreferences
import com.novelrealm.mobile.core.preference.store.AndroidPreference
import com.novelrealm.mobile.core.preference.store.AndroidPreferenceStore
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey

internal typealias PreferenceWrite = SharedPreferences.Editor.() -> Unit

/**
 * The preferences of one profile, served from its [settings] in memory: what the member sets under a key of
 * [SyncedPreferenceKey] is also told to [record], which stamps it for the sync (decision D10).
 */
internal class ProfilePreferenceStore(
    private val settings: AndroidPreferenceStore,
    private val record: (Map<String, PreferenceWrite>) -> Unit,
) : PreferenceStore {

    private var batch: MutableMap<String, PreferenceWrite>? = null

    override fun getString(key: String, defaultValue: String): Preference<String> =
        stamped(settings.getString(key, defaultValue))

    override fun getLong(key: String, defaultValue: Long): Preference<Long> =
        stamped(settings.getLong(key, defaultValue))

    override fun getInt(key: String, defaultValue: Int): Preference<Int> = stamped(settings.getInt(key, defaultValue))

    override fun getFloat(key: String, defaultValue: Float): Preference<Float> =
        stamped(settings.getFloat(key, defaultValue))

    override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> =
        stamped(settings.getBoolean(key, defaultValue))

    override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> =
        stamped(settings.getStringSet(key, defaultValue))

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): Preference<T> = stamped(settings.getObjectFromString(key, defaultValue, serializer, deserializer))

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): Preference<T> = stamped(settings.getObjectFromInt(key, defaultValue, serializer, deserializer))

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): Preference<Set<T>> = stamped(settings.getObjectSetFromStringSet(key, defaultValue, serializer, deserializer))

    override fun getAll(): Map<String, *> = settings.getAll()

    @Synchronized
    override fun edit(block: () -> Unit) {
        if (batch != null) return block()

        val changes = mutableMapOf<String, PreferenceWrite>()

        batch = changes

        try {
            block()
        } finally {
            batch = null
        }

        if (changes.isNotEmpty()) record(changes)
    }

    @Synchronized
    private fun change(key: String, write: PreferenceWrite) {
        val group = batch

        if (group == null) record(mapOf(key to write)) else group[key] = write
    }

    private fun <T> stamped(preference: AndroidPreference<T>): Preference<T> {
        val key = preference.key()

        if (SyncedPreferenceKey.of(key) == null) return preference

        return object : Preference<T> by preference {
            override fun set(value: T) = change(key, preference.write(key, value))
        }
    }
}

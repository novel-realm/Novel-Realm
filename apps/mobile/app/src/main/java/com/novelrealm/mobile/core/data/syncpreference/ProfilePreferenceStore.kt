package com.novelrealm.mobile.core.data.syncpreference

import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey

/**
 * The preferences of one profile, served from its [settings] in memory: what the member sets under a key of
 * [SyncedPreferenceKey] is also told to [record], which stamps it for the sync (decision D10).
 */
class ProfilePreferenceStore(private val settings: PreferenceStore, private val record: (String) -> Unit) :
    PreferenceStore {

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

    private fun <T> stamped(preference: Preference<T>): Preference<T> =
        if (SyncedPreferenceKey.of(preference.key()) == null) preference else Stamped(preference, record)
}

/** A synced preference: what the member sets is also recorded, stamped, in the profile. */
private class Stamped<T>(private val inner: Preference<T>, private val record: (String) -> Unit) :
    Preference<T> by inner {

    override fun set(value: T) {
        inner.set(value)
        record(inner.key())
    }
}

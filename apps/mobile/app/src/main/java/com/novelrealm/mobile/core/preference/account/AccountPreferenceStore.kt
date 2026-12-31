package com.novelrealm.mobile.core.preference.account

import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The preferences of the account signed in, each profile's own in the store [of] gives: one asked for once, as the
 * classes of preferences do, reads and writes at each call the store of the profile [current] names, and its changes
 * follow [profiles] from one store to the next.
 */
class AccountPreferenceStore(
    private val current: () -> ProfileKey,
    private val profiles: Flow<ProfileKey>,
    private val of: (ProfileKey) -> PreferenceStore,
) : PreferenceStore {

    override fun getString(key: String, defaultValue: String): Preference<String> =
        followed { getString(key, defaultValue) }

    override fun getLong(key: String, defaultValue: Long): Preference<Long> = followed { getLong(key, defaultValue) }

    override fun getInt(key: String, defaultValue: Int): Preference<Int> = followed { getInt(key, defaultValue) }

    override fun getFloat(key: String, defaultValue: Float): Preference<Float> =
        followed { getFloat(key, defaultValue) }

    override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> =
        followed { getBoolean(key, defaultValue) }

    override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> =
        followed { getStringSet(key, defaultValue) }

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): Preference<T> = followed { getObjectFromString(key, defaultValue, serializer, deserializer) }

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): Preference<T> = followed { getObjectFromInt(key, defaultValue, serializer, deserializer) }

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): Preference<Set<T>> = followed { getObjectSetFromStringSet(key, defaultValue, serializer, deserializer) }

    override fun edit(block: () -> Unit) = of(current()).edit(block)

    override fun getAll(): Map<String, *> = of(current()).getAll()

    private fun <T> followed(preference: PreferenceStore.() -> Preference<T>): Preference<T> =
        Followed({ of(current()).preference() }, profiles.distinctUntilChanged().map { of(it).preference() })
}

private class Followed<T>(private val now: () -> Preference<T>, private val all: Flow<Preference<T>>) : Preference<T> {

    override fun key(): String = now().key()

    override fun get(): T = now().get()

    override fun set(value: T) = now().set(value)

    override fun isSet(): Boolean = now().isSet()

    override fun delete() = now().delete()

    override fun defaultValue(): T = now().defaultValue()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun changes(): Flow<T> = all.flatMapLatest { it.changes() }

    override fun stateIn(scope: CoroutineScope): StateFlow<T> = changes().stateIn(scope, SharingStarted.Eagerly, get())
}

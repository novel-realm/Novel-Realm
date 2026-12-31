package com.novelrealm.mobile.core.preference.account

import com.novelrealm.mobile.core.preference.settings.NetworkPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore

/**
 * Whether the preference [key] is of the phone, the same whatever account is open: how the sites are reached, by one
 * client built with the app, and the names of the extensions seen in their index. Every other one is of an account.
 */
internal fun isPhonePreference(key: String): Boolean =
    key in NetworkPreferences.keys || key.startsWith(SourcePreferences.STUB_KEY)

/** The one store the preference classes read: the keys of the [phone] from its file, the others of the [account]. */
class SplitPreferenceStore(
    private val phone: PreferenceStore,
    private val account: PreferenceStore,
) : PreferenceStore {

    private fun storeOf(key: String): PreferenceStore = if (isPhonePreference(key)) phone else account

    override fun getString(key: String, defaultValue: String): Preference<String> =
        storeOf(key).getString(key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): Preference<Long> = storeOf(key).getLong(key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): Preference<Int> = storeOf(key).getInt(key, defaultValue)

    override fun getFloat(key: String, defaultValue: Float): Preference<Float> =
        storeOf(key).getFloat(key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> =
        storeOf(key).getBoolean(key, defaultValue)

    override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> =
        storeOf(key).getStringSet(key, defaultValue)

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): Preference<T> = storeOf(key).getObjectFromString(key, defaultValue, serializer, deserializer)

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): Preference<T> = storeOf(key).getObjectFromInt(key, defaultValue, serializer, deserializer)

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): Preference<Set<T>> = storeOf(key).getObjectSetFromStringSet(key, defaultValue, serializer, deserializer)

    override fun edit(block: () -> Unit) = account.edit(block)

    override fun getAll(): Map<String, *> = phone.getAll() + account.getAll()
}

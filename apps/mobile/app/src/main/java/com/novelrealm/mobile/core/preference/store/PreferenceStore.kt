// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88,
// core/common/src/main/kotlin/tachiyomi/core/common/preference/PreferenceStore.kt.
// Modified for Novel Realm: the package, and getEnum and getEnumSet read an unknown name as no constant.
package com.novelrealm.mobile.core.preference.store

fun interface PreferenceEditor {
    fun edit(block: () -> Unit)
}

/** Where preferences are kept: each `get*` gives the preference of a key, typed by the function. */
interface PreferenceStore {

    fun getString(key: String, defaultValue: String = ""): Preference<String>

    fun getLong(key: String, defaultValue: Long = 0): Preference<Long>

    fun getInt(key: String, defaultValue: Int = 0): Preference<Int>

    fun getFloat(key: String, defaultValue: Float = 0f): Preference<Float>

    fun getBoolean(key: String, defaultValue: Boolean = false): Preference<Boolean>

    fun getStringSet(key: String, defaultValue: Set<String> = emptySet()): Preference<Set<String>>

    fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): Preference<T>

    fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): Preference<T>

    fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): Preference<Set<T>>

    /** Keep a group of synced preference changes together where the store supports it. */
    val editor: PreferenceEditor get() = PreferenceEditor { it() }

    fun getAll(): Map<String, *>
}

private const val LONG_SEPARATOR = ","

fun PreferenceStore.getLongArray(key: String, defaultValue: List<Long>): Preference<List<Long>> =
    getObjectFromString(
        key = key,
        defaultValue = defaultValue,
        serializer = { it.joinToString(LONG_SEPARATOR) },
        deserializer = { it.split(LONG_SEPARATOR).mapNotNull(String::toLongOrNull) },
    )

/** An enum kept by its name; a name no constant has any more reads as [defaultValue]. */
inline fun <reified T : Enum<T>> PreferenceStore.getEnum(key: String, defaultValue: T): Preference<T> =
    getObjectFromString(
        key = key,
        defaultValue = defaultValue,
        serializer = { it.name },
        deserializer = { name -> enumValues<T>().firstOrNull { it.name == name } ?: defaultValue },
    )

inline fun <reified T : Enum<T>> PreferenceStore.getEnumSet(key: String, defaultValue: Set<T>): Preference<Set<T>> =
    getObjectSetFromStringSet(
        key = key,
        defaultValue = defaultValue,
        serializer = { it.name },
        deserializer = { name -> enumValues<T>().firstOrNull { it.name == name } },
    )

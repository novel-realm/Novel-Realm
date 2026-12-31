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
// core/common/src/main/kotlin/tachiyomi/core/common/preference/AndroidPreferenceStore.kt.
// Modified for Novel Realm: built by hand rather than injected, over a file of the app's own, that of the phone or of
// an account, rather than the default one of androidx.preference, which the app does not use.
package com.novelrealm.mobile.core.preference.store

import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** The preferences of one [SharedPreferences] file. */
class AndroidPreferenceStore(private val sharedPreferences: SharedPreferences) : PreferenceStore {

    private val keyFlow = sharedPreferences.keyFlow

    override fun getString(key: String, defaultValue: String): AndroidPreference<String> =
        AndroidPreference.StringPrimitive(sharedPreferences, keyFlow, key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): AndroidPreference<Long> =
        AndroidPreference.LongPrimitive(sharedPreferences, keyFlow, key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): AndroidPreference<Int> =
        AndroidPreference.IntPrimitive(sharedPreferences, keyFlow, key, defaultValue)

    override fun getFloat(key: String, defaultValue: Float): AndroidPreference<Float> =
        AndroidPreference.FloatPrimitive(sharedPreferences, keyFlow, key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): AndroidPreference<Boolean> =
        AndroidPreference.BooleanPrimitive(sharedPreferences, keyFlow, key, defaultValue)

    override fun getStringSet(key: String, defaultValue: Set<String>): AndroidPreference<Set<String>> =
        AndroidPreference.StringSetPrimitive(sharedPreferences, keyFlow, key, defaultValue)

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): AndroidPreference<T> =
        AndroidPreference.ObjectAsString(sharedPreferences, keyFlow, key, defaultValue, serializer, deserializer)

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): AndroidPreference<T> =
        AndroidPreference.ObjectAsInt(sharedPreferences, keyFlow, key, defaultValue, serializer, deserializer)

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): AndroidPreference<Set<T>> =
        AndroidPreference.ObjectSetAsStringSet(sharedPreferences, keyFlow, key, defaultValue, serializer, deserializer)

    override fun getAll(): Map<String, *> = sharedPreferences.all ?: emptyMap<String, Any>()
}

private val SharedPreferences.keyFlow: Flow<String?>
    get() = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key: String? -> trySend(key) }

        registerOnSharedPreferenceChangeListener(listener)
        awaitClose { unregisterOnSharedPreferenceChangeListener(listener) }
    }

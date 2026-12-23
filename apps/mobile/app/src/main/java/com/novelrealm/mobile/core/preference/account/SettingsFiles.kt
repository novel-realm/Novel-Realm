package com.novelrealm.mobile.core.preference.account

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.mobile.core.database.profile.ProfileKey
import java.util.concurrent.ConcurrentHashMap

private const val PHONE_FILE = "novelrealm_prefs"
private const val PROFILE_FILE = "novelrealm_settings_"

/**
 * The files of the preferences: that of the phone, and one per profile with the id of its account in the name. Android
 * loads a file on a thread of its own once it is opened, and a read waits for that load: the app opens them off the
 * main thread when it starts, so that the screens read them from memory.
 */
class SettingsFiles internal constructor(
    private val open: (String) -> SharedPreferences,
    private val delete: (String) -> Unit,
) {

    constructor(context: Context) :
        this({ context.getSharedPreferences(it, Context.MODE_PRIVATE) }, { context.deleteSharedPreferences(it) })

    private val profiles = ConcurrentHashMap<ProfileKey, SharedPreferences>()

    val phone: SharedPreferences by lazy { open(PHONE_FILE) }

    fun of(profile: ProfileKey): SharedPreferences = profiles.computeIfAbsent(profile) { open(nameOf(it)) }

    /** Empties the file of [profile] before it goes, for a screen that still holds one of its preferences. */
    fun forget(profile: ProfileKey) {
        of(profile).edit(commit = true) { clear() }
        delete(nameOf(profile))
    }

    private fun nameOf(profile: ProfileKey) = PROFILE_FILE + profile.name
}

/** Puts [value] under [key] with the type it has: one of those [SharedPreferences.getAll] gives. */
internal fun SharedPreferences.Editor.put(key: String, value: Any?) {
    when (value) {
        is Boolean -> putBoolean(key, value)
        is Int -> putInt(key, value)
        is Long -> putLong(key, value)
        is Float -> putFloat(key, value)
        is String -> putString(key, value)
        is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
    }
}

package com.novelrealm.mobile.core.data.syncpreference

import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.account.SettingsFiles
import com.novelrealm.mobile.core.preference.account.isPhonePreference
import com.novelrealm.mobile.core.preference.account.put
import com.novelrealm.mobile.core.preference.settings.SourcePreferences

/** The only preference kept by account before, its account at the end of the key. */
private val FORMER_RATINGS = "${SourcePreferences.HIDDEN_RATINGS_KEY}."

/** The preferences that name categories by their id or uuid in one account, and what the app counted for it. */
private val OF_ONE_ACCOUNT = setOf("defaultCategory", "library_update_categories", "library_update_categories_exclude",
    "pref_filter_updates_included_categories", "pref_filter_updates_excluded_categories", "download_new_categories",
    "download_new_categories_exclude", "remove_exclude_categories", "__APP_STATE_library_unseen_updates_count",
    "__APP_STATE_library_update_last_timestamp")

/**
 * The settings of a version whose accounts shared one file: they wait in the file of the phone until each account
 * known here has its own. The account open keeps them as they are; another one starts from the same, save what it
 * [chose] itself and what names the categories of the first; the phone then keeps only its own preferences.
 */
class FormerSettings(private val files: SettingsFiles, private val chose: (ProfileKey) -> Map<String, Any>) {

    /**
     * Gives the settings to [signedIn] and to the other [known] accounts. Signed out, the only account of the phone is
     * the one they are of; on a phone restored from a backup, which holds no account, they wait for the first to sign
     * in. They leave the file of the phone last, so an end of the app in between only starts this again, over values
     * nobody could change meanwhile.
     */
    fun handOut(signedIn: ProfileKey?, known: List<ProfileKey>) {
        val former = files.phone.all.filterKeys { !isPhonePreference(it) }
        val owner = signedIn ?: known.singleOrNull()

        if (former.isEmpty() || owner == null && known.isEmpty()) return

        owner?.let { files.of(it).putAbsent(former.of(it)) }

        known.filter { it != owner }.forEach { profile ->
            files.of(profile).putAbsent(former.of(profile) - OF_ONE_ACCOUNT + chose(profile))
        }

        files.phone.edit(commit = true) { former.keys.forEach(::remove) }
    }

    private fun Map<String, Any?>.of(profile: ProfileKey): Map<String, Any?> {
        val ratings = this[FORMER_RATINGS + profile.name]?.let { mapOf(SourcePreferences.HIDDEN_RATINGS_KEY to it) }

        return filterKeys { !it.startsWith(FORMER_RATINGS) } + ratings.orEmpty()
    }

    private fun SharedPreferences.putAbsent(values: Map<String, Any?>) = edit(commit = true) {
        values.filterKeys { !contains(it) }.forEach { (key, value) -> put(key, value) }
    }
}

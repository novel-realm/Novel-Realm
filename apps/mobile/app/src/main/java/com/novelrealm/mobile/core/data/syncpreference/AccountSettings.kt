package com.novelrealm.mobile.core.data.syncpreference

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.profile
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.account.AccountPreferenceStore
import com.novelrealm.mobile.core.preference.account.SettingsFiles
import com.novelrealm.mobile.core.preference.account.SplitPreferenceStore
import com.novelrealm.mobile.core.preference.store.AndroidPreferenceStore
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/**
 * The settings of each account of this phone, apart from those of the others: a file per profile, read from memory. The
 * account of the session names the file, not the database open, so that the theme changes together with the screens at
 * a sign-in, and the first frame is right after a switch of profile cut short.
 */
class AccountSettings(
    private val files: SettingsFiles,
    private val databases: ProfileDatabases,
    private val session: SessionStore,
    scope: CoroutineScope,
) {

    private val mirror = PreferenceMirror(files, databases.handler, scope)
    private val former = FormerSettings(files, ::chosenBy)

    // Read off the main thread: it opens the databases of the other accounts, once, after the update
    private val stores by lazy {
        former.handOut(session.account.value?.profile, accounts())
        mirror.start()

        ConcurrentHashMap<ProfileKey, PreferenceStore>()
    }

    /** The one store the preference classes read, which follows the account of the session. */
    val store: PreferenceStore = SplitPreferenceStore(AndroidPreferenceStore(files.phone),
        AccountPreferenceStore({ session.account.value.profile }, session.account.map { it.profile }, ::of))

    /** The settings of [profile], open or not. */
    fun of(profile: ProfileKey): PreferenceStore = stores.computeIfAbsent(profile) {
        if (profile is ProfileKey.Account) former.handOut(profile, emptyList())

        ProfilePreferenceStore(AndroidPreferenceStore(files.of(profile))) { changes -> mirror.record(profile, changes) }
    }

    /** Reads the settings of every profile of the phone, so that a switch finds those of the next one in memory. */
    fun load() {
        files.phone.all
        (accounts() + ProfileKey.Local + session.account.value.profile).distinct().forEach { of(it).getAll() }
    }

    fun forget(accountId: Long) {
        stores.remove(ProfileKey.Account(accountId))
        mirror.forget(ProfileKey.Account(accountId))
        files.forget(ProfileKey.Account(accountId))
    }

    private fun accounts(): List<ProfileKey> = databases.files.accounts().map(ProfileKey::Account)

    private fun chosenBy(profile: ProfileKey): Map<String, Any> = runCatching {
        runBlocking {
            databases.read(profile) {
                synced_preferenceQueries.getPreferences().awaitAsList().filter { it.modified_at > 0 }
                    .associate { it.key to it.value_ }
            }
        }
    }.map(::decodedSettings).getOrDefault(emptyMap())
}

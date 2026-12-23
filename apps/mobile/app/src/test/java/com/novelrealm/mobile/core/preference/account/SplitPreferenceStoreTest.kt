package com.novelrealm.mobile.core.preference.account

import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.settings.NetworkPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import com.novelrealm.mobile.core.preference.updates.UpdatesPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitPreferenceStoreTest {

    private val phone = InMemoryPreferenceStore()
    private val account = InMemoryPreferenceStore()
    private val store = SplitPreferenceStore(phone, account)

    @Test
    fun aSettingGoesToTheAccountUnlessItIsOneOfThePhone() {
        store.getBoolean(SyncedPreferenceKey.PURE_BLACK.key).set(true)
        store.getStringSet("source_languages").set(setOf("fr"))
        store.getInt("doh_provider").set(2)

        assertEquals(mapOf("pureBlack" to true, "source_languages" to setOf("fr")), account.getAll())
        assertEquals(mapOf("doh_provider" to 2), phone.getAll())
        assertEquals(phone.getAll() + account.getAll(), store.getAll())
    }

    @Test
    fun onlyTheNetworkOfTheSitesAndTheNamesOfTheExtensionsAreOfThePhone() {
        SourcePreferences(store).rememberExtension("lumiere", "Lumière", "fr")

        val network = NetworkPreferences(store, isDebugBuild = false)

        network.verboseLogging.set(true)
        network.dohProvider.set(1)
        network.defaultUserAgent.set("Agent")
        LibraryPreferences(store).run { displayMode.set(displayMode.get()); newUpdatesCount.set(3) }
        ReaderPreferences(store).fontSize.set(22)
        UiPreferences(store).run { themeMode.set(themeMode.get()); dateFormat.set(dateFormat.get()) }
        UpdatesPreferences(store).run { filterUnread.set(filterUnread.get()) }
        DownloadPreferences(store).downloadOnlyOverWifi.set(false)
        BasePreferences(store).incognitoMode.set(true)
        SourcePreferences(store).run { hiddenRatings.set(emptySet()); addedExtensions.set(setOf("lumiere")) }

        assertEquals(setOf("__APP_STATE_extension_stub_lumiere", "verbose_logging", "doh_provider",
            "default_user_agent"), phone.getAll().keys)
        assertEquals(setOf("pref_display_mode_library", "__APP_STATE_library_unseen_updates_count", "reader.fontSize",
            "themeMode", "calendar_date_format", "pref_filter_updates_unread", "pref_download_only_over_wifi_key",
            "__APP_STATE_incognito_mode", "__PRIVATE_hidden_content_ratings", "added_extensions"),
            account.getAll().keys)
    }
}

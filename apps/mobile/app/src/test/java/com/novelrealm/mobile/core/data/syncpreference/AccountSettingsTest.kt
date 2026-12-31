package com.novelrealm.mobile.core.data.syncpreference

import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.sync.SyncedPreferenceRepository
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.database.ProfilesFixture
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.account.SettingsFiles
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderFont
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val READER = 4L
private const val FRIEND = 5L
private const val NEWCOMER = 6L

/** A phone the reader and a friend sign in on in turn, over several starts of the app. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val disk = mutableMapOf<String, SharedPreferences>()
    private val identity = InMemorySharedPreferences()
    private val vault = InMemoryTokenVault()
    private val databases by lazy { ProfilesFixture(folder.root) }
    private val phone: SharedPreferences get() = disk.getOrPut("novelrealm_prefs", ::InMemorySharedPreferences)

    private inner class Start(scope: CoroutineScope) {
        val session = SessionStore(TokenStore(vault) { identity })
        val settings = AccountSettings(SettingsFiles({ disk.getOrPut(it, ::InMemorySharedPreferences) },
            { disk.remove(it) }), ProfileDatabases(databases.files, databases.opener, databases.handler), session,
            scope)
        val ui = UiPreferences(settings.store)
        val library = LibraryPreferences(settings.store)
        val sources = SourcePreferences(settings.store)

        suspend fun signIn(account: Long) {
            session.onAuthenticated("token-$account", "member-$account", account)
            databases.profiles.open(ProfileKey.Account(account))
        }

        suspend fun signOut() {
            session.onLoggedOut()
            databases.profiles.open(ProfileKey.Local)
        }
    }

    /** The app as it starts: what is only in memory is gone. */
    private fun TestScope.start() = Start(CoroutineScope(backgroundScope.coroutineContext +
        UnconfinedTestDispatcher(testScheduler)))

    private suspend fun chose(account: Long, key: String, value: String) {
        databases.profiles.open(ProfileKey.Account(account))
        SyncedPreferenceRepository(databases.handler).set(key, value)
    }

    @Test
    fun eachAccountFindsItsOwnSettingsBackAndANewOneStartsFromTheDefaults() = runTest {
        val app = start()

        app.signIn(READER)
        app.ui.themeMode.set(ThemeMode.DARK)
        app.library.portraitColumns.set(4)
        app.sources.hiddenRatings.set(setOf(ContentRating.ADULT))
        app.signOut()

        assertEquals(ThemeMode.SYSTEM, app.ui.appearance().themeMode)

        app.signIn(FRIEND)

        assertEquals(ThemeMode.SYSTEM to 2, app.ui.themeMode.get() to app.library.portraitColumns.get())
        assertEquals(emptySet<ContentRating>(), app.sources.hiddenRatings.get())

        app.ui.themeMode.set(ThemeMode.LIGHT)
        app.signOut()

        val next = start()

        next.signIn(READER)

        assertEquals(ThemeMode.DARK to 4, next.ui.themeMode.get() to next.library.portraitColumns.get())
        assertEquals(setOf(ContentRating.ADULT), next.sources.hiddenRatings.get())

        next.signIn(FRIEND)

        assertEquals(ThemeMode.LIGHT, next.ui.themeMode.get())
    }

    @Test
    fun theUpdateLeavesThePhonesSettingsToTheAccountOpenAndTheSameToTheOthersWithWhatTheyChose() = runTest {
        chose(FRIEND, "themeMode", "\"light\"")
        chose(READER, "themeMode", "\"dark\"")
        identity.edit { putBoolean("signed_in", true); putLong("user_id", READER) }
        phone.edit {
            putString("themeMode", "dark")
            putInt("pref_library_columns_portrait_key", 4)
            putString("defaultCategory", "a-shelf-of-the-reader")
            putStringSet("library_update_categories", setOf("a-shelf-of-the-reader"))
            putInt("__APP_STATE_library_unseen_updates_count", 7)
            putStringSet("__PRIVATE_hidden_content_ratings.$READER", setOf("ADULT"))
            putStringSet("__PRIVATE_hidden_content_ratings.$FRIEND", setOf("MIXED"))
            putInt("doh_provider", 2)
        }

        val app = start()

        assertEquals(ThemeMode.DARK to 4, app.ui.themeMode.get() to app.library.portraitColumns.get())
        assertEquals("a-shelf-of-the-reader" to 7,
            app.library.defaultCategory.get() to app.library.newUpdatesCount.get())
        assertEquals(setOf(ContentRating.ADULT), app.sources.hiddenRatings.get())
        assertEquals(mapOf("doh_provider" to 2), phone.all)

        app.session.onAuthenticated("token", "friend", FRIEND)

        assertEquals(ThemeMode.LIGHT to 4, app.ui.themeMode.get() to app.library.portraitColumns.get())
        assertEquals("" to 0, app.library.defaultCategory.get() to app.library.newUpdatesCount.get())
        assertEquals(emptySet<String>(), app.library.updateCategories.get())
        assertEquals(setOf(ContentRating.MIXED), app.sources.hiddenRatings.get())

        app.session.onAuthenticated("token", "newcomer", NEWCOMER)

        assertEquals(ThemeMode.SYSTEM to 2, app.ui.themeMode.get() to app.library.portraitColumns.get())
    }

    @Test
    fun anUpdateWhileSignedOutLeavesThePhonesSettingsWholeToItsOnlyAccount() = runTest {
        chose(READER, "themeMode", "\"dark\"")
        databases.profiles.open(ProfileKey.Local)
        phone.edit {
            putString("themeMode", "dark")
            putStringSet("library_update_categories", setOf("a-shelf-of-the-reader"))
        }

        val app = start()

        app.settings.load()
        app.signIn(READER)

        assertEquals(ThemeMode.DARK, app.ui.themeMode.get())
        assertEquals(setOf("a-shelf-of-the-reader"), app.library.updateCategories.get())
        assertEquals(emptyMap<String, Any>(), phone.all)
    }

    @Test
    fun theSettingsOfAFormerBackupWaitOnANewPhoneForTheFirstAccountToSignIn() = runTest {
        phone.edit { putInt("pref_library_update_interval_key", 12); putInt("doh_provider", 2) }

        start().settings.load()

        val app = start()

        app.settings.load()

        assertEquals(0, app.library.autoUpdateInterval.get())

        app.signIn(READER)

        assertEquals(12, app.library.autoUpdateInterval.get())
        assertEquals(mapOf("doh_provider" to 2), phone.all)

        app.signIn(FRIEND)

        assertEquals(0, app.library.autoUpdateInterval.get())
    }

    @Test
    fun anUpdateCutShortGoesOnAndKeepsWhatAnAccountAlreadyReceived() = runTest {
        databases.profiles.open(ProfileKey.Account(FRIEND))
        databases.profiles.open(ProfileKey.Account(READER))
        identity.edit { putBoolean("signed_in", true); putLong("user_id", READER) }
        disk["novelrealm_settings_$READER"] = InMemorySharedPreferences()
            .apply { edit { putString("themeMode", "dark") } }
        phone.edit { putString("themeMode", "dark"); putString("accent", "ocean") }

        start().settings.load()

        assertEquals(mapOf("themeMode" to "dark", "accent" to "ocean"), disk["novelrealm_settings_$READER"]?.all)
        assertEquals(mapOf("themeMode" to "dark", "accent" to "ocean"), disk["novelrealm_settings_$FRIEND"]?.all)
        assertEquals(emptyMap<String, Any>(), phone.all)
    }

    @Test
    fun aSettingChangedBeforeItsDatabaseOpensIsStampedThereAndInNoOther() = runTest {
        val app = start()
        val rows = SyncedPreferenceRepository(databases.handler)

        app.signIn(READER)
        app.session.onAuthenticated("token", "friend", FRIEND)
        app.ui.themeMode.set(ThemeMode.DARK)

        assertEquals(emptyMap<String, String>(), rows.getAll())

        databases.profiles.open(ProfileKey.Account(FRIEND))

        assertEquals(mapOf("themeMode" to "\"dark\""), rows.getAll())
    }

    @Test
    fun anEarlierSnapshotCannotUndoThePaperResetWhileTheDatabaseCatchesUp() = runTest {
        val app = Start(backgroundScope)
        app.signIn(READER)

        val reading = ReaderPreferences(app.settings.store)

        databases.handler.write {
            database.synced_preferenceQueries.fromSync("reader.themeId", "\"sepia\"", stamp)
            database.synced_preferenceQueries.fromSync("reader.fontId", "\"serif\"", stamp)
        }

        reading.set(ReaderSettings(theme = ReaderTheme.SEPIA, font = ReaderFont.SERIF))
        reading.set(ReaderSettings.DEFAULT)
        testScheduler.runCurrent()

        val saved = SyncedPreferenceRepository(databases.handler).getAll()
        assertEquals("\"clair\"", saved["reader.themeId"])
        assertEquals("\"sans\"", saved["reader.fontId"])
        assertEquals(ReaderSettings.DEFAULT, reading.settings())
    }

    @Test
    fun aResetAtTheEndOfAStreamOfEditsAlwaysReachesTheDatabase() = runTest {
        val app = Start(backgroundScope)
        app.signIn(READER)

        val reading = ReaderPreferences(app.settings.store)

        testScheduler.runCurrent()

        for (size in 18..28) {
            reading.update { it.copy(theme = ReaderTheme.SEPIA, fontSize = size) }
            yield()
        }

        reading.set(ReaderSettings.DEFAULT)
        testScheduler.runCurrent()

        val saved = SyncedPreferenceRepository(databases.handler).getAll()

        assertEquals(ReaderSettings.DEFAULT, reading.settings())
        assertEquals("\"clair\"", saved["reader.themeId"])
        assertEquals("17", saved["reader.fontSize"])
    }

    @Test
    fun listenersSeeTheWholeResetAndAnUndoWhileOffline() = runTest {
        val app = start()
        app.signIn(READER)

        val reading = ReaderPreferences(app.settings.store)
        val earlier = ReaderSettings(theme = ReaderTheme.SEPIA, font = ReaderFont.SERIF)

        reading.set(earlier)

        val seen = mutableListOf<ReaderSettings>()
        val file = disk.getValue("novelrealm_settings_$READER")
        file.registerOnSharedPreferenceChangeListener { _, _ -> seen += reading.settings() }
        reading.set(ReaderSettings.DEFAULT)
        reading.set(earlier)

        assertEquals(listOf(ReaderSettings.DEFAULT, earlier), seen.distinct())

        val saved = SyncedPreferenceRepository(databases.handler).getAll()
        assertEquals(mapOf("reader.themeId" to "\"sepia\"", "reader.fontId" to "\"serif\""), saved)
    }

    @Test
    fun aSettingAnotherDeviceSentReachesTheSettingsOfItsAccountAlone() = runTest {
        val app = start()

        app.signIn(READER)
        databases.handler.write { database.synced_preferenceQueries.fromSync("pureBlack", "true", stamp) }

        assertEquals(true, app.ui.themeDarkAmoled.get())

        app.signIn(FRIEND)

        assertFalse(app.ui.themeDarkAmoled.get())
    }

    @Test
    fun anErasedAccountLeavesNoFileAndComesBackToTheDefaults() = runTest {
        val app = start()

        app.signIn(READER)
        app.ui.themeMode.set(ThemeMode.DARK)
        app.signOut()
        app.settings.forget(READER)

        assertFalse("novelrealm_settings_$READER" in disk)

        app.session.onAuthenticated("token", "reader", READER)

        assertEquals(ThemeMode.SYSTEM, app.ui.themeMode.get())
    }
}

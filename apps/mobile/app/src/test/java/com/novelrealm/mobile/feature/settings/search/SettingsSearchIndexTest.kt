package com.novelrealm.mobile.feature.settings.search

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.preferencescreen.preferenceKey
import com.novelrealm.mobile.feature.settings.hub.SettingsNavigation.Page
import com.novelrealm.mobile.feature.settings.hub.settingsDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchIndexTest {
    private val appearance = SettingsSection(Page.Appearance, "Appearance", listOf(
        Preference.Group("Theme", listOf(
            Preference.Custom("Theme mode", "System, light, dark") {},
            Preference.Switch("Black theme", false, {}, visible = false),
        )),
        Preference.Group("Display", listOf(Preference.Choice("Date format", 1, mapOf(1 to "05/12/2026"), {}))),
    ))

    private val reader = SettingsSection(Page.Reader, "Reader", listOf(
        Preference.Group("Screen", listOf(Preference.Switch("Keep the screen awake", true, {}),
            Preference.Switch("Download over Wi-Fi only", true, {}))),
        Preference.Info("Margins apply to every novel"),
        Preference.Text("Reset to default settings", PreferenceOptions("Margins, font, and background")),
    ))

    private val index = settingsIndex(listOf(appearance, reader))

    @Test
    fun aRowIsFoundByWordsOfItsTitleOrSubtitleInAnyOrderWithoutCaseOrAccents() {
        assertEquals(listOf("Theme mode"), index.search("  DARK theme ").map { it.title })
        assertEquals(listOf("Keep the screen awake"), index.search("screen awake").map { it.title })
        assertEquals(listOf("Date format"), index.search("05/12").map { it.title })
        assertEquals(listOf("Download over Wi-Fi only"), index.search("wifi").map { it.title })
    }

    @Test
    fun aResultLeadsToItsScreenUnderTheBreadcrumbsOfItsGroup() {
        val found = index.search("keep").single()

        assertEquals(Page.Reader, found.page)
        assertEquals("Reader > Screen", found.breadcrumbs)
        assertEquals(preferenceKey("Screen", "Keep the screen awake"), found.key)
        assertEquals("Reader", index.search("reset").single().breadcrumbs)
    }

    @Test
    fun aGroupHeaderIsFoundAndLeadsToItsScreen() {
        val found = index.search("display").single()

        assertEquals("Display", found.title)
        assertEquals("Appearance", found.breadcrumbs)
    }

    @Test
    fun hiddenRowsNotesAndBlankQueriesFindNothing() {
        assertTrue(index.search("black theme").isEmpty())
        assertTrue(index.search("margins apply").isEmpty())
        assertTrue(index.search("   ").isEmpty())
        assertTrue(index.search("nonexistent").isEmpty())
    }

    @Test
    fun theSearchKeepsTheOrderOfTheScreensAndStopsAtTenResults() {
        val many = SettingsSection(Page.Library, "Library", (1..12).map { Preference.Text("Shelf $it") })
        val results = settingsIndex(listOf(appearance, many)).search("shelf")

        assertEquals(10, results.size)
        assertEquals("Shelf 1", results.first().title)
        assertEquals(listOf(Page.Appearance, Page.Library), settingsIndex(listOf(appearance, many))
            .search("e").map { it.page }.distinct())
    }

    @Test
    fun theDirectoryListsEveryCategoryOnceInMihonsOrderWithASummary() {
        assertEquals(listOf(R.string.settings_appearance_title, R.string.settings_library_title,
            R.string.settings_reader_title, R.string.settings_downloads_title, R.string.common_explore_title,
            R.string.settings_account_title, R.string.settings_notifications_title, R.string.settings_storage_title,
            R.string.settings_privacy_title, R.string.settings_advanced_title, R.string.settings_about_title),
            settingsDirectory.map { it.label })
        assertEquals(Page.entries, settingsDirectory.map { it.page })
        assertTrue(settingsDirectory.filter { it.page != Page.About }.all { (it.subtitle ?: 0) > 0 })
        assertNull(settingsDirectory.single { it.page == Page.About }.subtitle)
    }
}

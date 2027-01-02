// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.hub

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.settings.hub.SettingsNavigation.Page

/**
 * The main list of the settings, each category with Mihon's summary of what it holds; About has none, its row showing
 * the name and the version of the app as Mihon's does.
 */
internal val settingsDirectory = listOf(
    SettingsEntry(Page.Appearance, R.string.settings_appearance_title, Icons.Outlined.Palette,
        R.string.settings_appearance_summary),
    SettingsEntry(Page.Library, R.string.settings_library_title, Icons.Outlined.CollectionsBookmark,
        R.string.settings_library_summary),
    SettingsEntry(Page.Reader, R.string.settings_reader_title, Icons.AutoMirrored.Outlined.ChromeReaderMode,
        R.string.settings_reader_summary),
    SettingsEntry(Page.Downloads, R.string.settings_downloads_title, Icons.Outlined.Download,
        R.string.settings_downloads_summary),
    SettingsEntry(Page.Explore, R.string.common_explore_title, Icons.Outlined.Explore,
        R.string.settings_explore_summary),
    SettingsEntry(Page.Account, R.string.settings_account_title, Icons.Outlined.Person,
        R.string.settings_account_summary),
    SettingsEntry(Page.Notifications, R.string.settings_notifications_title, Icons.Outlined.Notifications,
        R.string.settings_notifications_summary),
    SettingsEntry(Page.Storage, R.string.settings_storage_title, Icons.Outlined.Storage,
        R.string.settings_storage_summary),
    SettingsEntry(Page.Privacy, R.string.settings_privacy_title, Icons.Outlined.Security,
        R.string.settings_privacy_summary),
    SettingsEntry(Page.Advanced, R.string.settings_advanced_title, Icons.Outlined.Code,
        R.string.settings_advanced_summary),
    SettingsEntry(Page.About, R.string.settings_about_title, Icons.Outlined.Info, null),
)

internal fun settingsEntry(page: Page): SettingsEntry = settingsDirectory.first { it.page == page }

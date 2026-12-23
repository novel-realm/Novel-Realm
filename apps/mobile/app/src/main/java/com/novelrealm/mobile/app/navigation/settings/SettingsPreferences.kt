package com.novelrealm.mobile.app.navigation.settings

import androidx.compose.runtime.Composable
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.feature.account.security.accountSearchScreen
import com.novelrealm.mobile.feature.appearance.theme.appearanceSearchScreen
import com.novelrealm.mobile.feature.messages.settings.messageNotificationScreen
import com.novelrealm.mobile.feature.messages.settings.messagePrivacyScreen
import com.novelrealm.mobile.feature.reader.settings.readerSearchScreen
import com.novelrealm.mobile.feature.settings.about.aboutSearchScreen
import com.novelrealm.mobile.feature.settings.advanced.advancedSearchScreen
import com.novelrealm.mobile.feature.settings.downloads.downloadSearchScreen
import com.novelrealm.mobile.feature.settings.hub.SettingsNavigation
import com.novelrealm.mobile.feature.settings.library.librarySearchScreen
import com.novelrealm.mobile.feature.settings.notifications.notificationSearchScreen
import com.novelrealm.mobile.feature.settings.privacy.privacySearchScreen
import com.novelrealm.mobile.feature.settings.storage.storageSearchScreen

/**
 * What a category of the settings lists, as its screen draws it, for the search to read: features own their rows.
 */
@Composable
internal fun settingsPreferences(page: SettingsNavigation.Page): List<Preference> = when (page) {
    SettingsNavigation.Page.Appearance -> appearanceSearchScreen()
    SettingsNavigation.Page.Library -> librarySearchScreen()
    SettingsNavigation.Page.Downloads -> downloadSearchScreen()
    SettingsNavigation.Page.Storage -> storageSearchScreen()
    SettingsNavigation.Page.Reader -> readerSearchScreen()
    SettingsNavigation.Page.Account -> accountSearchScreen()
    SettingsNavigation.Page.Notifications -> notificationSearchScreen() + messageNotificationScreen().rows
    SettingsNavigation.Page.Privacy -> privacySearchScreen() + messagePrivacyScreen(null).rows
    SettingsNavigation.Page.Advanced -> advancedSearchScreen()
    SettingsNavigation.Page.About -> aboutSearchScreen()
}

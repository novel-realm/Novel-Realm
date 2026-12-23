package com.novelrealm.mobile.feature.settings.notifications

import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationSettingsScreenTest {
    private val device = DeviceNotifications(true, emptyList()) {}
    private val labels = NotificationSettingsLabels("Device", "Allow notifications", "Enabled", "Disabled",
        "On", "Off", "Library", "Hide titles", "On this device")

    @Test
    fun libraryTitlesAreHiddenByASwitchOfThisDevice() {
        val actions = mutableListOf<NotificationSettingsAction>()
        val rows = notificationPreferences(device, NotificationSettingsUiState(), labels) { actions += it }
        val library = rows.single { it.title == labels.library } as Preference.Group
        val privacy = library.items.single() as Preference.Switch

        privacy.onChange(true)

        assertEquals(listOf(true, false, true), listOf(privacy.visible, privacy.checked, privacy.options.enabled))
        assertEquals(labels.hideTitlesSummary, privacy.subtitle)
        assertEquals(listOf(NotificationSettingsAction.HideLibraryTitles(true)), actions)
    }
}

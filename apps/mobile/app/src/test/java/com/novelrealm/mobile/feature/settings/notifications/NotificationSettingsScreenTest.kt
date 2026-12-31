package com.novelrealm.mobile.feature.settings.notifications

import android.app.NotificationManager
import android.provider.Settings
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.ShadeChannelGroup
import com.novelrealm.mobile.core.data.shade.createShadeChannels
import com.novelrealm.mobile.core.data.shade.turnOff
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NotificationSettingsScreenTest {
    @get:Rule val screen = ScreenshotRule()

    private val library = LibraryPreferences(InMemoryPreferenceStore())
    private val context get() = screen.compose.activity
    private val manager by lazy { NotificationManagerCompat.from(context) }
    private val hideTitles by lazy { context.getString(R.string.settings_hide_library_titles_label) }

    private var rows = emptyList<Preference>()

    private val groups get() = rows.filterIsInstance<Preference.Group>().filter { it.visible }

    private fun show() {
        val model = NotificationSettingsViewModel(library)

        screen.show { rows = notificationSearchScreen(model) }
        screen.compose.waitForIdle()
    }

    @Test
    fun theChannelsStandUnderTheirGroupInTheOrderOfTheCode() {
        createShadeChannels(context, ShadeChannel.entries.reversed())

        show()

        val expected = ShadeChannelGroup.entries.associate { group ->
            val channels = ShadeChannel.entries.filter { it.group == group }.map { context.getString(it.title) }

            context.getString(group.title) to channels + listOfNotNull(
                hideTitles.takeIf { group == ShadeChannelGroup.LIBRARY })
        }

        assertEquals(context.getString(R.string.settings_notifications_allow_label), rows.first().title)
        assertEquals(expected.toList(), groups.map { group -> group.title to group.items.map { it.title } })
    }

    @Test
    fun aChannelNoGroupKnowsStaysOnThePageAndOpensItsSettings() {
        manager.createNotificationChannel(NotificationChannelCompat.Builder("elsewhere",
            NotificationManagerCompat.IMPORTANCE_NONE).setName("Divers").build())

        show()

        val unknown = rows[1] as Preference.Text

        checkNotNull(unknown.onClick).invoke()

        val opened = shadowOf(context).nextStartedActivity

        assertEquals("Divers" to context.getString(R.string.settings_notifications_disabled_label),
            unknown.title to unknown.subtitle)
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, opened.action)
        assertEquals("elsewhere", opened.getStringExtra(Settings.EXTRA_CHANNEL_ID))
    }

    @Test
    fun aChannelTurnedOffWithItsGroupLeadsToTheSettingsOfTheAppThatTurnItBackOn() {
        createShadeChannels(context, ShadeChannel.entries)
        context.turnOff(ShadeChannelGroup.FOLLOWERS)

        show()

        val followers = groups.single { it.title == context.getString(ShadeChannelGroup.FOLLOWERS.title) }.items
        val off = context.getString(R.string.settings_notifications_disabled_label)

        checkNotNull((followers.first() as Preference.Text).onClick).invoke()

        assertEquals(List(followers.size) { off }, followers.map { it.subtitle })
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(context).nextStartedActivity.action)
    }

    @Test
    fun onlyTheSettingOfTheAppRemainsOnceThePhoneRefusesTheNotifications() {
        createShadeChannels(context, ShadeChannel.entries)
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)

        show()

        assertEquals(context.getString(R.string.settings_notifications_disabled_state),
            (rows.first() as Preference.Text).subtitle)
        assertEquals(listOf(hideTitles), groups.single().items.filter { it.visible }.map { it.title })
    }

    @Test
    fun libraryTitlesAreHiddenByTheLastSwitchOfTheLibrary() {
        val actions = mutableListOf<NotificationSettingsAction>()
        val labels = NotificationSettingsLabels("Allow", "On", "Off", "Enabled", "Disabled", "Hide titles",
            "On this device", mapOf(ShadeChannelGroup.LIBRARY to "Library"))
        val device = DeviceNotifications(true, listOf(ChannelRow("New chapters", true, ShadeChannelGroup.LIBRARY) {}))
            {}
        val rows = notificationPreferences(device, NotificationSettingsUiState(), labels) { actions += it }
        val privacy = (rows.last() as Preference.Group).items.last() as Preference.Switch

        privacy.onChange(true)

        assertEquals(listOf(true, false, true), listOf(privacy.visible, privacy.checked, privacy.options.enabled))
        assertEquals(labels.hideTitlesSummary, privacy.subtitle)
        assertEquals(listOf(NotificationSettingsAction.HideLibraryTitles(true)), actions)
    }
}

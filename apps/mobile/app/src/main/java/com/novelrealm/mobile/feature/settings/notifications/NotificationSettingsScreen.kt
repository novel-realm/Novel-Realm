// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.notifications

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.ShadeChannelGroup
import com.novelrealm.mobile.core.data.shade.groupsOff
import com.novelrealm.mobile.core.data.shade.isOn
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold

/** What the system and the app notify. [onBack] is null beside the list of the settings on a tablet. */
@Composable
internal fun NotificationSettingsScreen(onBack: (() -> Unit)?, modifier: Modifier = Modifier,
    viewModel: NotificationSettingsViewModel = viewModel(factory = NotificationSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.settings_notifications_title), onBack),
        notificationPreferences(deviceNotifications(), state, notificationSettingsLabels(), viewModel::onAction),
        modifier)
}

@Composable
internal fun notificationSearchScreen(
    viewModel: NotificationSettingsViewModel = viewModel(factory = NotificationSettingsViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    return notificationPreferences(deviceNotifications(), state, notificationSettingsLabels()) {}
}

/** What the system lets the app show, by channel in the order of the page; [open] leads to its settings. */
internal data class DeviceNotifications(val enabled: Boolean, val channels: List<ChannelRow>, val open: () -> Unit)

/** A channel of the system, without a [group] when this version of the app does not know it. */
internal data class ChannelRow(val name: String, val enabled: Boolean, val group: ShadeChannelGroup?,
    val open: () -> Unit)

internal data class NotificationSettingsLabels(val allow: String, val enabled: String, val disabled: String,
    val enabledState: String, val disabledState: String, val hideTitles: String, val hideTitlesSummary: String,
    val groups: Map<ShadeChannelGroup, String>)

@Composable
private fun notificationSettingsLabels() = NotificationSettingsLabels(
    stringResource(R.string.settings_notifications_allow_label),
    stringResource(R.string.settings_notifications_enabled_label),
    stringResource(R.string.settings_notifications_disabled_label),
    stringResource(R.string.settings_notifications_enabled_state),
    stringResource(R.string.settings_notifications_disabled_state),
    stringResource(R.string.settings_hide_library_titles_label),
    stringResource(R.string.settings_hide_library_titles_summary),
    ShadeChannelGroup.entries.associateWith { stringResource(it.title) },
)

/** The channels under their group, those no group knows right under the switch of the whole app. */
internal fun notificationPreferences(device: DeviceNotifications, state: NotificationSettingsUiState,
    labels: NotificationSettingsLabels, onAction: (NotificationSettingsAction) -> Unit): List<Preference> {
    val allow = Preference.Text(labels.allow,
        PreferenceOptions(if (device.enabled) labels.enabledState else labels.disabledState), onClick = device.open)

    val channels = device.channels.groupBy({ it.group }) { channel ->
        Preference.Text(channel.name, PreferenceOptions(if (channel.enabled) labels.enabled else labels.disabled),
            visible = device.enabled, onClick = channel.open)
    }

    val hideTitles = Preference.Switch(labels.hideTitles, state.hideLibraryTitles,
        { onAction(NotificationSettingsAction.HideLibraryTitles(it)) }, PreferenceOptions(labels.hideTitlesSummary))

    return listOf(allow) + channels[null].orEmpty() + labels.groups.map { (group, title) ->
        val rows = channels[group].orEmpty() + listOfNotNull(hideTitles.takeIf { group == ShadeChannelGroup.LIBRARY })

        Preference.Group(title, rows, visible = rows.any { it.visible })
    }
}

/** What the system allows, read again whenever the screen comes back, as the user may have changed it there. */
@Composable
private fun deviceNotifications(): DeviceNotifications {
    val context = LocalContext.current
    var device by remember(context) { mutableStateOf(context.readNotifications()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { device = context.readNotifications() }

    return device
}

private fun Context.readNotifications(): DeviceNotifications {
    val manager = NotificationManagerCompat.from(this)
    val groupsOff = manager.groupsOff()
    val known = ShadeChannel.entries.associateBy { it.id }
    val channels = manager.notificationChannelsCompat.sortedBy { known[it.id]?.ordinal ?: -1 }.map { channel ->
        ChannelRow(channel.name.toString(), channel.isOn(groupsOff), known[channel.id]?.group) {
            // The page of a channel does not turn its group back on: that of the app does.
            openNotifications(channel.id.takeIf { channel.group !in groupsOff })
        }
    }

    return DeviceNotifications(manager.areNotificationsEnabled(), channels) { openNotifications() }
}

private fun Context.openNotifications(channelId: String? = null) {
    val action = if (channelId == null) Settings.ACTION_APP_NOTIFICATION_SETTINGS else
        Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
    val intent = Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

    if (channelId != null) intent.putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
    startActivity(intent)
}

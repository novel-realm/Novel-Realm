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
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.core.ui.settings.PreferenceSection

/**
 * What the system and the app notify, then what [messages] lends of the messages. [onBack] is null beside the list of
 * the settings on a tablet, which has no way back.
 */
@Composable
internal fun NotificationSettingsScreen(onBack: (() -> Unit)?, modifier: Modifier = Modifier,
    viewModel: NotificationSettingsViewModel = viewModel(factory = NotificationSettingsViewModel.Factory),
    messages: @Composable () -> PreferenceSection = { PreferenceSection() }) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val rows = notificationPreferences(deviceNotifications(), state, notificationSettingsLabels(), viewModel::onAction)
    val lent = messages()

    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.settings_notifications_title), onBack),
        rows + lent.rows, modifier, lent.feedback)
}

/** The notifications the system lets the app post, by category, opened in the settings of the system. */
internal data class DeviceNotifications(val enabled: Boolean, val channels: List<Pair<String, Boolean>>,
    val open: (String?) -> Unit)

@Composable
internal fun notificationSearchScreen(
    viewModel: NotificationSettingsViewModel = viewModel(factory = NotificationSettingsViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    return notificationPreferences(deviceNotifications(), state, notificationSettingsLabels()) {}
}

internal data class NotificationSettingsLabels(val device: String, val allow: String, val enabled: String,
    val disabled: String, val enabledState: String, val disabledState: String, val library: String,
    val hideTitles: String, val hideTitlesSummary: String)

@Composable
private fun notificationSettingsLabels() = NotificationSettingsLabels(
    stringResource(R.string.settings_notifications_device_title),
    stringResource(R.string.settings_notifications_allow_label),
    stringResource(R.string.settings_notifications_enabled_label),
    stringResource(R.string.settings_notifications_disabled_label),
    stringResource(R.string.settings_notifications_enabled_state),
    stringResource(R.string.settings_notifications_disabled_state),
    stringResource(R.string.settings_library_title),
    stringResource(R.string.settings_hide_library_titles_label),
    stringResource(R.string.settings_hide_library_titles_summary),
)

internal fun notificationPreferences(device: DeviceNotifications, state: NotificationSettingsUiState,
    labels: NotificationSettingsLabels, onAction: (NotificationSettingsAction) -> Unit): List<Preference> = listOf(
    Preference.Group(labels.device, listOf(
        Preference.Text(labels.allow,
            PreferenceOptions(if (device.enabled) labels.enabledState else labels.disabledState),
            onClick = { device.open(null) }),
    ) + device.channels.map { (name, enabled) ->
        Preference.Text(name, PreferenceOptions(if (enabled) labels.enabled else labels.disabled),
            visible = device.enabled,
            onClick = { device.open(name) })
    }),
    Preference.Group(labels.library, listOf(
        Preference.Switch(labels.hideTitles, state.hideLibraryTitles,
            { onAction(NotificationSettingsAction.HideLibraryTitles(it)) },
            PreferenceOptions(subtitle = labels.hideTitlesSummary)),
    )),
)

/** What the system allows, read again whenever the screen comes back, as the user may have changed it there. */
@Composable
private fun deviceNotifications(): DeviceNotifications {
    val context = LocalContext.current
    val manager = remember(context) { NotificationManagerCompat.from(context) }
    var enabled by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    var channels by remember { mutableStateOf(manager.notificationChannelsCompat.toList()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        enabled = manager.areNotificationsEnabled()
        channels = manager.notificationChannelsCompat.toList()
    }

    val byName = channels.sortedBy { it.name.toString() }
    val rows = byName.map { it.name.toString() to (it.importance != NotificationManagerCompat.IMPORTANCE_NONE) }

    return DeviceNotifications(enabled, rows) { name ->
        context.openNotifications(byName.firstOrNull { it.name.toString() == name }?.id)
    }
}

private fun Context.openNotifications(channelId: String? = null) {
    val action = if (channelId == null) Settings.ACTION_APP_NOTIFICATION_SETTINGS else
        Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
    val intent = Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

    if (channelId != null) intent.putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
    startActivity(intent)
}

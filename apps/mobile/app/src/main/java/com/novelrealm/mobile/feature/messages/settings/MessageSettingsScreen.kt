// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.messages.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.AudienceChoice
import com.novelrealm.client.model.EffectiveAudience
import com.novelrealm.client.model.MessagingSettingsRequest
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.core.ui.settings.PreferenceSection
import com.novelrealm.mobile.feature.messages.chrome.messageFeedback

@Composable
internal fun MessageSettingsScreen(navigation: MessageSettingsNavigation, modifier: Modifier = Modifier,
    viewModel: MessageSettingsViewModel = viewModel(factory = MessageSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedback = messageFeedback(state.busy, state.error, state.settings != null) {
        viewModel.onAction(MessageSettingsAction.Retry) }
    val change = { patch: MessagingSettingsRequest -> viewModel.onAction(MessageSettingsAction.Change(patch)) }
    val rows = messagePreferences(state, change).items + previewPreference(state, change)

    PreferenceScaffold(
        NrTopBarSpec(stringResource(com.novelrealm.mobile.R.string.messages_mailbox_title), navigation.onBack),
        rows, modifier, feedback)
}

/**
 * The « Messages » group the privacy settings show under the profile. A private profile changes who may write when the
 * member chose no audience, so the group reloads once [privateProfile] changes, the server knowing which it became. It
 * also reloads when the profile answers after both failed: the retry of the screen asks for the profile alone.
 */
@Composable
internal fun messagePrivacyScreen(privateProfile: Boolean?,
    viewModel: MessageSettingsViewModel = viewModel(factory = MessageSettingsViewModel.Factory)): PreferenceSection {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reload = { viewModel.onAction(MessageSettingsAction.Retry) }
    var known by remember { mutableStateOf(privateProfile) }
    SideEffect(privateProfile) {
        if (known != null && privateProfile != known || state.error != null) reload()

        if (privateProfile != null) known = privateProfile
    }

    return PreferenceSection(listOf(messagePreferences(state) { viewModel.onAction(MessageSettingsAction.Change(it)) }),
        messageFeedback(state.busy, state.error, hasContent = true, reload))
}

/** The « Messages » group of the notification settings: the previews, whose value is read again on each return. */
@Composable
internal fun messageNotificationScreen(
    viewModel: MessageSettingsViewModel = viewModel(factory = MessageSettingsViewModel.Factory),
): PreferenceSection {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reload = { viewModel.onAction(MessageSettingsAction.Retry) }
    ReloadEffect(returnsOnly = true, onStart = reload)

    val preview = previewPreference(state) { viewModel.onAction(MessageSettingsAction.Change(it)) }
    val title = stringResource(com.novelrealm.mobile.R.string.messages_mailbox_title)

    return PreferenceSection(listOf(Preference.Group(title, listOf(preview))),
        messageFeedback(state.busy, state.error, hasContent = true, reload))
}

/** The server's value for an account that never changed it, shown disabled until the account answers. */
private const val PUSH_PREVIEWS_BY_DEFAULT = true

/** Whether a notification shows the text of a message: one row, on both screens that list it. */
@Composable
private fun previewPreference(state: MessageSettingsUiState, change: (MessagingSettingsRequest) -> Unit) =
    Preference.Switch(stringResource(com.novelrealm.mobile.R.string.messages_settings_notification_preview),
        state.settings?.pushPreviews ?: PUSH_PREVIEWS_BY_DEFAULT,
        { change(MessagingSettingsRequest(pushPreviews = it)) },
        PreferenceOptions(enabled = !state.busy && state.settings != null, subtitle = stringResource(
            com.novelrealm.mobile.R.string.messages_settings_notification_preview_info)))

private val audienceLabels = mapOf(
    AudienceChoice.EVERYONE.name to com.novelrealm.mobile.R.string.messages_settings_everyone,
    AudienceChoice.FOLLOWING.name to com.novelrealm.mobile.R.string.messages_settings_following,
    AudienceChoice.NOBODY.name to com.novelrealm.mobile.R.string.messages_settings_nobody)

/** The audiences offered, with their labels: the followers are the default of a private profile, and only its own. */
internal fun audienceChoices(profileDefault: EffectiveAudience?): Map<String, Int> =
    if (profileDefault != EffectiveAudience.FOLLOWERS) audienceLabels
    else mapOf(profileDefault.name to com.novelrealm.mobile.R.string.messages_settings_followers_private) +
        audienceLabels

/** The followers are no audience the server can hold as a choice: picking them gives the default back. */
internal fun audienceChange(choice: String): MessagingSettingsRequest =
    AudienceChoice.entries.firstOrNull { it.name == choice }?.let { MessagingSettingsRequest(whoCanWrite = it) }
        ?: MessagingSettingsRequest(useProfileDefault = true)

/** Who may write to the member, and the read receipts, shown disabled until the account answers. */
@Composable
internal fun messagePreferences(state: MessageSettingsUiState, change: (MessagingSettingsRequest) -> Unit):
    Preference.Group {
    val settings = state.settings
    val entries = audienceChoices(settings?.defaultAudience).mapValues { stringResource(it.value) }
    val options = PreferenceOptions(enabled = !state.busy && settings != null)

    return Preference.Group(stringResource(com.novelrealm.mobile.R.string.messages_mailbox_title), listOf(
        Preference.Choice(
            stringResource(com.novelrealm.mobile.R.string.messages_settings_who_can_write),
            settings?.effectiveAudience?.name.orEmpty(), entries, { change(audienceChange(it)) }, options),
        Preference.Info(stringResource(com.novelrealm.mobile.R.string.messages_settings_everyone_info)),
        Preference.Switch(stringResource(com.novelrealm.mobile.R.string.messages_settings_read_receipts),
            settings?.readReceipts == true,
            { change(MessagingSettingsRequest(readReceipts = it)) },
            options.copy(subtitle = stringResource(
                com.novelrealm.mobile.R.string.messages_settings_read_receipts_info))),
    ))
}

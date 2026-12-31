// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.messages.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.novelrealm.mobile.feature.messages.chrome.messageFeedback

@Composable
internal fun MessageSettingsScreen(navigation: MessageSettingsNavigation, modifier: Modifier = Modifier,
    viewModel: MessageSettingsViewModel = viewModel(factory = MessageSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReloadEffect(returnsOnly = true) { viewModel.onAction(MessageSettingsAction.Load) }

    val feedback = messageFeedback(state.busy, state.error, state.settings != null) {
        viewModel.onAction(MessageSettingsAction.Retry) }
    val change = { patch: MessagingSettingsRequest -> viewModel.onAction(MessageSettingsAction.Change(patch)) }

    PreferenceScaffold(
        NrTopBarSpec(stringResource(com.novelrealm.mobile.R.string.notification_channel_direct_title),
            navigation.onBack),
        messagePreferences(state, change), modifier, feedback)
}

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

/** The three settings of the private messages, disabled while the account answers. */
@Composable
private fun messagePreferences(state: MessageSettingsUiState, change: (MessagingSettingsRequest) -> Unit):
    List<Preference> {
    val settings = state.settings
    val entries = audienceChoices(settings?.defaultAudience).mapValues { stringResource(it.value) }
    val options = PreferenceOptions(enabled = !state.busy && settings != null)

    return listOf(
        Preference.Choice(
            stringResource(com.novelrealm.mobile.R.string.messages_settings_who_can_write),
            settings?.effectiveAudience?.name.orEmpty(), entries, { change(audienceChange(it)) }, options),
        Preference.Info(stringResource(com.novelrealm.mobile.R.string.messages_settings_everyone_info)),
        Preference.Switch(stringResource(com.novelrealm.mobile.R.string.messages_settings_read_receipts),
            settings?.readReceipts == true,
            { change(MessagingSettingsRequest(readReceipts = it)) },
            options.copy(subtitle = stringResource(
                com.novelrealm.mobile.R.string.messages_settings_read_receipts_info))),
        Preference.Switch(stringResource(com.novelrealm.mobile.R.string.messages_settings_notification_preview),
            settings?.pushPreviews == true,
            { change(MessagingSettingsRequest(pushPreviews = it)) },
            options.copy(subtitle = stringResource(
                com.novelrealm.mobile.R.string.messages_settings_notification_preview_info))),
    )
}

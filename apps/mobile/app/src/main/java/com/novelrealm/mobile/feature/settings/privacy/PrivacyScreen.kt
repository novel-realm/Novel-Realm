// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.privacy

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.feature.settings.group.settingsFeedback

@Composable
internal fun PrivacyScreen(navigation: PrivacyNavigation, modifier: Modifier = Modifier,
    viewModel: PrivacyViewModel = viewModel(factory = PrivacyViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reload = { viewModel.onAction(PrivacyAction.Load()) }
    ReloadEffect(onStart = reload)

    val links = PrivacyLinks({
        viewModel.onAction(PrivacyAction.Change(SocialPreferencesRequest(privateProfile = it)))
    }, navigation.onPreview, navigation.onCustomize, navigation.onBlocked, navigation.onMuted, navigation.onMessages)

    val items = privacyPreferences(state, links, privacySettingsLabels())
    val feedback = settingsFeedback(state.isShown, state.error, reload)

    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.settings_privacy_title), navigation.onBack),
        items, modifier, feedback)
}

@Composable
internal fun privacySearchScreen(viewModel: PrivacyViewModel = viewModel(factory = PrivacyViewModel.Factory)):
    List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReloadEffect { viewModel.onAction(PrivacyAction.Load()) }

    return privacyPreferences(state, PrivacyLinks({}, {}, {}, {}, {}, {}), privacySettingsLabels())
}

/** Settings for profile visibility, blocks and muted content. */
internal data class PrivacyLinks(val onPrivate: (Boolean) -> Unit, val onPreview: (Long) -> Unit,
    val onCustomize: () -> Unit, val onBlocked: () -> Unit, val onMuted: () -> Unit, val onMessages: () -> Unit)

internal data class PrivacySettingsLabels(val profile: String, val privateProfile: String, val privateSummary: String,
    val viewAsMember: String, val visibility: String, val visibilitySummary: String, val members: String,
    val blockedMembers: String, val mutedMembers: String, val messages: String, val direct: String,
    val directSummary: String)

@Composable
private fun privacySettingsLabels() = PrivacySettingsLabels(stringResource(R.string.settings_profile_title),
    stringResource(R.string.settings_private_profile_label), stringResource(R.string.settings_private_profile_summary),
    stringResource(R.string.settings_view_as_member_label), stringResource(R.string.settings_profile_visibility_label),
    stringResource(R.string.settings_profile_visibility_summary), stringResource(R.string.settings_members_title),
    stringResource(R.string.settings_blocked_members_title), stringResource(R.string.settings_muted_members_title),
    stringResource(R.string.messages_mailbox_title), stringResource(R.string.notification_channel_direct_title),
    stringResource(R.string.settings_direct_messages_summary))

internal fun privacyPreferences(state: PrivacyUiState, links: PrivacyLinks,
    labels: PrivacySettingsLabels): List<Preference> {
    val prefs = state.preferences
    val memberId = state.memberId

    return listOf(Preference.Group(labels.profile, listOf(
        Preference.Switch(labels.privateProfile, prefs?.privateProfile == true,
            links.onPrivate, PreferenceOptions(labels.privateSummary, enabled = !state.busy),
            visible = prefs != null),
        Preference.Text(labels.viewAsMember,
            PreferenceOptions(icon = Icons.Outlined.Visibility),
            visible = memberId != null, onClick = { memberId?.let(links.onPreview) }),
        Preference.Text(labels.visibility, PreferenceOptions(labels.visibilitySummary),
            onClick = links.onCustomize),
    )), Preference.Group(labels.members, listOf(
        Preference.Text(labels.blockedMembers, onClick = links.onBlocked),
        Preference.Text(labels.mutedMembers, onClick = links.onMuted),
    )), Preference.Group(labels.messages, listOf(
        Preference.Text(labels.direct, PreferenceOptions(labels.directSummary), onClick = links.onMessages),
    )))
}

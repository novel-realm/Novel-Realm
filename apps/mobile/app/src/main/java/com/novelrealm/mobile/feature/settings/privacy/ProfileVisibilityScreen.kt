package com.novelrealm.mobile.feature.settings.privacy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.settings.PreferencePage
import com.novelrealm.mobile.core.ui.visibility.ProfileVisibility
import com.novelrealm.mobile.core.ui.visibility.ProfileVisibilityRows
import com.novelrealm.mobile.core.ui.visibility.VisibilityActions
import com.novelrealm.mobile.feature.settings.group.settingsFeedback

@Composable
internal fun ProfileVisibilityScreen(navigation: ProfileVisibilityNavigation, modifier: Modifier = Modifier,
    viewModel: PrivacyViewModel = viewModel(factory = PrivacyViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reload = { viewModel.onAction(PrivacyAction.Load(preview = true)) }
    ReloadEffect(onStart = reload)

    val bar = NrTopBarSpec(stringResource(R.string.settings_profile_visibility_label), navigation.onBack)
    val feedback = settingsFeedback(state.preferences != null, state.error, reload)

    PreferencePage(bar, modifier, feedback) { padding ->
        val prefs = state.preferences ?: return@PreferencePage
        val visibility = ProfileVisibility(prefs.showComments, prefs.showStats, prefs.shareLibrary,
            prefs.sharedShelfIds.toSet(), prefs.privateProfile)
        val change = { patch: SocialPreferencesRequest -> viewModel.onAction(PrivacyAction.Change(patch)) }

        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding)) {
            ProfileVisibilityRows(visibility, VisibilityActions(
                { change(SocialPreferencesRequest(showComments = it)) },
                { change(SocialPreferencesRequest(showStats = it)) },
                { change(SocialPreferencesRequest(shareLibrary = it)) }, navigation.onShelves,
                { change(SocialPreferencesRequest(shareLibrary = true, sharedShelfIds = it)) }))

            state.memberId?.let { id ->
                NrDivider()
                TextPreferenceWidget(stringResource(R.string.profile_preview_profile_as_member_label),
                    onPreferenceClick = { navigation.onPreview(id) })
            }
        }
    }
}

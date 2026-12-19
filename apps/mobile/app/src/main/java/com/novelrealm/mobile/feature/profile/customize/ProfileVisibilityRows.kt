package com.novelrealm.mobile.feature.profile.customize

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.SwitchPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TogglePreference

/**
 * The tabs members may see, each with its audience in words. Quotes and Activity have no switch: they only
 * ever hold what the member chose to publish.
 */
@Composable
internal fun ProfileVisibilityRows(state: CustomizeUiState, onAction: (CustomizeAction) -> Unit,
    navigation: CustomizeNavigation) {
    val preferences = state.preferences ?: return
    val draft = state.draft ?: return
    val private = preferences.privateProfile
    val enabled = !state.saving

    VisibilitySwitch(Visibility(R.string.settings_profile_comments_label, draft.showComments, private, enabled)) {
        onAction(CustomizeAction.ShowComments(it))
    }

    VisibilitySwitch(Visibility(R.string.profile_statistics_label, draft.showStats, private, enabled)) {
        onAction(CustomizeAction.ShowStats(it))
    }

    VisibilitySwitch(Visibility(R.string.profile_library_tab_label, draft.shareLibrary, private, enabled)) {
        if (it && !preferences.shareLibrary) navigation.onShelves(true) else onAction(CustomizeAction.ShareLibrary(it))
    }

    if (draft.shareLibrary) {
        val amount = preferences.sharedShelfIds.size
        val count = pluralStringResource(R.plurals.profile_shared_shelf_count, amount, amount)
        val options = PreferenceOptions(count, Icons.Outlined.CollectionsBookmark)
        TextPreferenceWidget(stringResource(R.string.profile_shared_shelves_label), options = options,
            onPreferenceClick = { navigation.onShelves(false) })
    }
}

private data class Visibility(@StringRes val title: Int, val shown: Boolean, val privateProfile: Boolean,
    val enabled: Boolean)

@Composable
private fun VisibilitySwitch(visibility: Visibility, change: (Boolean) -> Unit) {
    SwitchPreferenceWidget(TogglePreference(stringResource(visibility.title), visibility.shown, PreferenceOptions(
        subtitle = stringResource(audienceLabel(visibility.shown, visibility.privateProfile)),
        enabled = visibility.enabled)), change)
}

package com.novelrealm.mobile.feature.profile.customize

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.novelrealm.mobile.core.ui.backstack.entryHandle
import com.novelrealm.mobile.core.ui.visibility.DRAFT_SHELVES
import com.novelrealm.mobile.core.ui.visibility.ProfileVisibility
import com.novelrealm.mobile.core.ui.visibility.ProfileVisibilityRows
import com.novelrealm.mobile.core.ui.visibility.VisibilityActions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceGroupHeader
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

/** [bannerUrl] is the banner the profile shows, a picture just picked included. */
@Composable
internal fun CustomizeSections(state: CustomizeUiState, onAction: (CustomizeAction) -> Unit,
    navigation: CustomizeNavigation, bannerUrl: String?) {
    val draft = state.draft ?: return

    Column {
        PreferenceGroupHeader(stringResource(R.string.profile_customization_colors_title))
        AccentSwatches(draft.accent, bannerUrl, !state.saving) { onAction(CustomizeAction.SetAccent(it)) }

        PreferenceGroupHeader(stringResource(R.string.profile_customization_showcase_title))
        ShowcaseRows(state, navigation)

        PreferenceGroupHeader(stringResource(R.string.settings_profile_visibility_label))

        val handle = LocalViewModelStoreOwner.current.entryHandle
        val visibility = ProfileVisibility(draft.showComments, draft.showStats, draft.shareLibrary, draft.sharedIds,
            state.preferences?.privateProfile == true, !state.saving, Icons.Outlined.CollectionsBookmark)

        ProfileVisibilityRows(visibility, VisibilityActions(
            { onAction(CustomizeAction.ShowComments(it)) }, { onAction(CustomizeAction.ShowStats(it)) },
            { onAction(CustomizeAction.ShareLibrary(it)) }, { enable ->
                handle?.set(DRAFT_SHELVES, state.changes?.sharedShelfIds?.toLongArray())
                navigation.onShelves(enable)
            }, { onAction(CustomizeAction.ChooseShelves(it)) }))

        state.profile?.let { profile ->
            val preview = NrButtonSpec(
                stringResource(R.string.profile_preview_profile_as_member_label), NrButtonKind.Text,
                icon = Icons.Outlined.Visibility)
            NrButton(preview, { navigation.onPreview(profile.member.id) }, Modifier.padding(NrSpace.sm))
        }
    }
}

package com.novelrealm.mobile.core.ui.visibility

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.novelrealm.mobile.core.ui.backstack.entryHandle
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.SwitchPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TogglePreference

internal const val DRAFT_SHELVES = "draft-shelves"
internal const val CHOSEN_SHELVES = "chosen-shelves"

internal data class ProfileVisibility(val showComments: Boolean, val showStats: Boolean, val shareLibrary: Boolean,
    val sharedIds: Set<Long>, val privateProfile: Boolean, val enabled: Boolean = true, val icon: ImageVector? = null)

internal data class VisibilityActions(val comments: (Boolean) -> Unit, val stats: (Boolean) -> Unit,
    val library: (Boolean) -> Unit, val open: (Boolean) -> Unit, val choose: (List<Long>) -> Unit)

@Composable
internal fun ProfileVisibilityRows(state: ProfileVisibility, actions: VisibilityActions) {
    val handle = LocalViewModelStoreOwner.current.entryHandle
    val result = handle?.getStateFlow<LongArray?>(CHOSEN_SHELVES, null)?.collectAsStateWithLifecycle()?.value

    LaunchedEffect(result) {
        if (handle != null && result != null) {
            actions.choose(result.toList())
            handle[CHOSEN_SHELVES] = null
        }
    }

    val private = state.privateProfile
    val enabled = state.enabled
    val amount = state.sharedIds.size
    val sharing = state.shareLibrary && amount > 0

    VisibilitySwitch(Visibility(R.string.settings_profile_comments_label, state.showComments, private, enabled),
        actions.comments)
    VisibilitySwitch(Visibility(R.string.profile_statistics_label, state.showStats, private, enabled), actions.stats)
    VisibilitySwitch(Visibility(R.string.profile_library_tab_label, sharing, private, enabled)) {
        if (it && amount == 0) actions.open(true) else actions.library(it)
    }

    if (sharing) {
        val count = pluralStringResource(R.plurals.profile_shared_shelf_count, amount, amount)
        val options = PreferenceOptions(count, state.icon, enabled)
        TextPreferenceWidget(stringResource(R.string.profile_shared_shelves_label), options = options,
            onPreferenceClick = { actions.open(false) })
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

/** Who sees a tab the owner may open to members, said under its switch. */
internal fun audienceLabel(shown: Boolean, privateProfile: Boolean): Int = when {
    !shown -> R.string.profile_audience_only_you
    privateProfile -> R.string.profile_audience_followers
    else -> R.string.profile_audience_all_members
}

package com.novelrealm.mobile.feature.socialfeed.states

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.feature.socialfeed.suggestions.FollowingFeedPanel
import com.novelrealm.mobile.feature.socialfeed.suggestions.SuggestionLinks

/** An empty « Communauté »: one icon and one line; « Publier » keeps its place at the bottom. */
@Composable
fun CommunityEmpty(modifier: Modifier = Modifier) {
    EmptyContent(stringResource(com.novelrealm.mobile.R.string.feed_empty_first_post), modifier) {
        StateIcon(Icons.Outlined.EditNote)
    }
}

/**
 * Where an empty « Abonnements » leads: to « Communauté », to the search of readers to follow, and to the profile of a
 * reader it suggests or a [message] to them.
 */
data class FeedElsewhere(val community: () -> Unit, val readers: () -> Unit, val profile: (Long) -> Unit,
    val message: (Long) -> Unit)

/** An empty « Abonnements »: « Communauté » meanwhile, then readers to follow right here; [say] shows a failure. */
@Composable
fun FollowingEmpty(elsewhere: FeedElsewhere, say: (UiText) -> Unit, modifier: Modifier = Modifier) {
    FollowingFeedPanel(SuggestionLinks(elsewhere.profile, elsewhere.message, elsewhere.readers, say),
        elsewhere.community, modifier)
}

/** A tab that could not load anything: the reason and « Réessayer », as on the other screens of the app. */
@Composable
fun FeedError(message: String, retry: () -> Unit, modifier: Modifier = Modifier) {
    val retryCommand = EmptyScreenCommand(
        stringResource(com.novelrealm.mobile.R.string.common_retry), Icons.Outlined.Refresh, retry,
    )

    EmptyContent(message, modifier, listOf(retryCommand)) {
        StateIcon(Icons.Outlined.CloudOff)
    }
}

/** The end of « Abonnements »: everything is read; « Communauté » and other readers have more. */
@Composable
fun CaughtUpRow(elsewhere: FeedElsewhere, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(NrSpace.xl), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrIcon(NrIconSpec(Icons.Outlined.CheckCircle, null), Modifier.size(NrSize.iconAction),
            tint = materialAppearance().colors.inkMuted)
        NrText(NrTextRole.Secondary, stringResource(com.novelrealm.mobile.R.string.feed_caught_up_state))
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            NrPillButton(
                NrPillSpec(stringResource(com.novelrealm.mobile.R.string.feed_view_community_label),
                    NrPillStyle.Outlined),
                elsewhere.community,
            )

            NrPillButton(
                NrPillSpec(stringResource(com.novelrealm.mobile.R.string.feed_find_readers_label),
                    NrPillStyle.Outlined),
                elsewhere.readers,
            )
        }
    }
}

@Composable
private fun StateIcon(icon: ImageVector) {
    NrIcon(NrIconSpec(icon, null), Modifier.size(NrSize.iconState), tint = materialAppearance().colors.inkMuted)
}

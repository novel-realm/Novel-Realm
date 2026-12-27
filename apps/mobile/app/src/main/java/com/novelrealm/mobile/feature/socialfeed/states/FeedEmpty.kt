package com.novelrealm.mobile.feature.socialfeed.states

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun FeedEmpty(modifier: Modifier = Modifier) {
    EmptyContent(stringResource(com.novelrealm.mobile.R.string.feed_empty_first_post), modifier) {
        StateIcon(Icons.Outlined.EditNote)
    }
}

@Composable
fun FeedError(message: String, retry: () -> Unit, modifier: Modifier = Modifier) {
    val retryCommand = EmptyScreenCommand(
        stringResource(com.novelrealm.mobile.R.string.common_retry), Icons.Outlined.Refresh, retry,
    )

    EmptyContent(message, modifier, listOf(retryCommand)) {
        StateIcon(Icons.Outlined.CloudOff)
    }
}

@Composable
private fun StateIcon(icon: ImageVector) {
    NrIcon(NrIconSpec(icon, null), Modifier.size(NrSize.iconState), tint = materialAppearance().colors.inkMuted)
}

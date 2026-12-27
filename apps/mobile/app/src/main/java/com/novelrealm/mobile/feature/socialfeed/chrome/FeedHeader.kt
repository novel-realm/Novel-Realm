package com.novelrealm.mobile.feature.socialfeed.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.appbar.pageChromeColor
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.ui.notification.MessagesButton
import com.novelrealm.mobile.core.ui.notification.NotificationBell
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec

val FeedHeaderHeight = NrSize.bar + NrLayout.hairline

data class FeedHeaderSpec(
    val search: () -> Unit,
    val messages: () -> Unit,
    val unreadMessages: () -> Long,
    val bell: () -> NotificationBellSpec?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedHeader(spec: FeedHeaderSpec, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(pageChromeColor())) {
        AppBar(stringResource(R.string.feed_title), options = AppBarOptions(
            windowInsets = WindowInsets(0), actions = {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.feed_search_readers_description),
                Icons.Outlined.Search), spec.search)
            MessagesButton(spec.unreadMessages, spec.messages)

            NotificationBell(spec.bell)
        }))

        NrDivider()
    }
}

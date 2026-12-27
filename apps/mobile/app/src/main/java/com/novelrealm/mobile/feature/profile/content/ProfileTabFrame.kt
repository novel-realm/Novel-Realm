package com.novelrealm.mobile.feature.profile.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import kotlin.math.roundToInt

/** The profile header can push the bottom of a tab below the window. Keep Undo above that edge. */
@Composable
internal fun ProfileTabFrame(args: ProfileTabArgs, notices: NrNoticeQueue, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    var below by remember { mutableFloatStateOf(0f) }

    Box(modifier.fillMaxSize().onGloballyPositioned {
        below = (it.localToWindow(Offset(0f, it.size.height.toFloat())).y - it.boundsInWindow().bottom)
            .coerceAtLeast(0f)
    }) {
        content()
        NrSnackbarHost(notices, Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .padding(bottom = args.contentPadding.calculateBottomPadding())
            .offset { IntOffset(0, -below.roundToInt()) })
    }
}

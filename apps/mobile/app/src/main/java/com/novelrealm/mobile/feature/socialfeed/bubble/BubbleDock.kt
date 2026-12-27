package com.novelrealm.mobile.feature.socialfeed.bubble

import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeTop
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import kotlin.math.roundToInt

@Stable
class BubbleDock {
    var visible by mutableStateOf(false)
    var bottom by mutableIntStateOf(0)
    var blocked by mutableStateOf(false)
    var published by mutableStateOf(false)
    val notices = NrNoticeTop()
}

/** The feed supplies the disc's resting place, including the sliding tab bar. */
@Composable
internal fun BubbleAnchor(dock: BubbleDock, list: LazyListState, toTop: () -> Unit,
    modifier: Modifier = Modifier) {
    LifecycleResumeEffect(dock) {
        dock.visible = true
        onPauseOrDispose { dock.visible = false }
    }

    LaunchedEffect(list, dock.blocked) {
        if (dock.blocked) list.stopScroll()
    }

    SideEffect(dock.published, dock.visible) {
        if (dock.published && dock.visible) {
            dock.published = false
            toTop()
        }
    }

    Spacer(modifier.size(NrSize.field).onGloballyPositioned {
        dock.bottom = it.findRootCoordinates().size.height - it.positionInRoot().y.roundToInt() - it.size.height
    })
}

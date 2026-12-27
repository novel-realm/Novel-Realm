package com.novelrealm.mobile.core.ui.comment.list

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadStyle

internal sealed interface DiscussionLayout {
    class Inline(val style: CommentThreadStyle) : DiscussionLayout

    class Viewport(
        val height: Dp,
        val pinned: @Composable () -> Unit = {},
        val list: LazyListState? = null,
        val topInset: Dp = NrSpace.none,
        val header: (@Composable () -> Unit)? = null,
    ) : DiscussionLayout
}

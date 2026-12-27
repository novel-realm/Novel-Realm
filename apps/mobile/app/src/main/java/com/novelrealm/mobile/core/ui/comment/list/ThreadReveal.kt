package com.novelrealm.mobile.core.ui.comment.list

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.containsComment

private const val REPLY_SPAN_IN_MARGINS = 3

/** A reply is at the end of its thread. Leave room for the bars when bringing it into view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.threadReveal(root: ThreadComment, revealedId: Long?): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val size = remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { NrSize.expandedBar.toPx() }
    val target = revealedId?.takeIf { root.containsComment(it) }

    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect

        // The new message, or the replies it unfolds, is measured on the next frame.
        withFrameNanos { }

        val end = size.value.height.toFloat()
        val start = if (target == root.id) 0f else end - margin * REPLY_SPAN_IN_MARGINS
        requester.bringIntoView(Rect(0f, start - margin, size.value.width.toFloat(), end + margin))
    }

    return bringIntoViewRequester(requester).onSizeChanged { size.value = it }
}

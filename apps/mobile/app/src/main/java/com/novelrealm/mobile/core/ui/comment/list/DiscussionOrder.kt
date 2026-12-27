package com.novelrealm.mobile.core.ui.comment.list

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.commentsTitle

@Composable
internal fun DiscussionHeading(state: DiscussionUiState, send: (DiscussionAction) -> Unit,
    modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Section, commentsTitle(state.total).resolve(), Modifier.weight(1f))
        DiscussionOrder(state, send)
    }
}

@Composable
private fun DiscussionOrder(state: DiscussionUiState, send: (DiscussionAction) -> Unit) {
    if (state.orders.size < 2) return

    var open by remember { mutableStateOf(false) }
    val items = state.orders.map { order ->
        NrMenuItemSpec(stringResource(order.label), {
            open = false
            send(DiscussionAction.Order(order))
        })
    }

    val current = stringResource(state.order.label)

    NrMenu(NrMenuSpec(open, items, current), onDismissRequest = { open = false }) {
        NrIconButton(NrIconButtonSpec(current, Icons.AutoMirrored.Filled.Sort), { open = true },
            Modifier.compactTouchTarget(NrSpace.xxl))
    }
}

private val CommentOrder.label: Int
    get() = when (this) {
        CommentOrder.Newest -> R.string.download_queue_newest_label
        CommentOrder.Discussed -> R.string.ui_comment_discussed_label
        CommentOrder.Oldest -> R.string.download_queue_oldest_label
    }

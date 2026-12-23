package com.novelrealm.mobile.feature.profile.comments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.previewmenu.NrPreviewEvents
import com.novelrealm.mobile.core.designsystem.previewmenu.NrPreviewMenu
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.profile.content.TabPlaceholder
import com.novelrealm.mobile.feature.profile.paging.ProfilePageFooter
import com.novelrealm.mobile.feature.profile.content.onlyYouNotice
import com.novelrealm.mobile.feature.profile.pager.ProfileTabEdges

/**
 * The comments of a profile, the newest first, each in its chapter. The owner deletes one from its long press. [list]
 * is hoisted so that the panel can bring it back to the top.
 */
@Composable
internal fun ProfileCommentsTab(state: ProfileCommentsUiState, onAction: (ProfileCommentsAction) -> Unit,
    edges: ProfileTabEdges, list: LazyListState = rememberLazyListState()) {
    val padding = PaddingValues(top = NrSpace.sm, bottom = NrSpace.hero + edges.padding.calculateBottomPadding())

    LazyColumn(Modifier.fillMaxSize(), list, padding) {
        onlyYouNotice(edges)
        items(state.rows, key = { it.comment.rowKey }) { row -> CommentListItem(row, state, onAction) }

        if (state.page.empty) {
            item(key = "empty") { TabPlaceholder(Icons.Outlined.ChatBubbleOutline,
                stringResource(R.string.profile_comments_empty)) }
        }

        // Unkeyed: a keyed footer would hold the scroll on itself when the first page arrives above it.
        item { ProfilePageFooter(state.page) { onAction(ProfileCommentsAction.Load(it)) } }
    }
}

@Composable
private fun CommentListItem(row: CommentRow, state: ProfileCommentsUiState, onAction: (ProfileCommentsAction) -> Unit) {
    val comment = row.comment
    val events = CommentEvents(
        onOpen = { onAction(ProfileCommentsAction.Open(comment)) },
        onNovel = { onAction(ProfileCommentsAction.OpenNovel(CommunityNovel(comment.novelId, comment.novelRef))) },
        onMember = { onAction(ProfileCommentsAction.OpenMember(it)) },
        onReveal = { onAction(ProfileCommentsAction.Reveal(comment)) },
    )

    if (state.owner) {
        OwnCommentItem(row, events) { onAction(ProfileCommentsAction.Delete(comment)) }
    } else {
        ProfileCommentItem(row, mine = false, events, Modifier.clickable(onClick = events.onOpen))
    }
}

/**
 * The owner's comment opens on a tap and offers its deletion on a long press, undone from the snackbar. A swipe would
 * fight the pager's own, which turns the tabs.
 */
@Composable
private fun OwnCommentItem(row: CommentRow, events: CommentEvents, delete: () -> Unit) {
    var menu by remember(row.comment.rowKey) { mutableStateOf(false) }
    val remove = NrMenuItemSpec(stringResource(R.string.common_delete), {
        menu = false
        delete()
    }, Icons.Outlined.Delete, destructive = true)

    NrPreviewMenu(NrMenuSpec(menu, listOf(remove), stringResource(R.string.profile_comment_options_title)),
        NrPreviewEvents(events.onOpen, { menu = true }, { menu = false })) {
        ProfileCommentItem(row, mine = true, events)
    }
}

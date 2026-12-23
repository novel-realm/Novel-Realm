package com.novelrealm.mobile.feature.profile.comments

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.ui.noticequeue.removalNotices
import com.novelrealm.mobile.feature.profile.content.ProfileContentNavigation
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.content.TabSignals
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabRefresh
import com.novelrealm.mobile.feature.profile.paging.reading
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import kotlin.math.roundToInt

/**
 * The "Commentaires" tab of a profile. While the profile's header shows, the tab runs below the screen: its snackbar
 * rises by the part hidden, so that Undo stays in sight.
 */
@Composable
fun ProfileCommentsPanel(args: ProfileTabArgs, modifier: Modifier = Modifier,
    viewModel: ProfileCommentsViewModel = viewModel(key = ProfileTabKey.viewModelKey("comments", args.member),
        factory = ProfileCommentsViewModel.factory(ProfileTabKey.of(args.member)))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    var below by remember { mutableFloatStateOf(0f) }
    val navigation = args.navigation
    val onAction: (ProfileCommentsAction) -> Unit = { action ->
        when (action) {
            is ProfileCommentsAction.Open -> navigation.open(destination(action.comment))
            is ProfileCommentsAction.OpenNovel -> navigation.onNovel(action.novel)
            is ProfileCommentsAction.OpenMember -> navigation.open(PublicProfileRoute(action.memberId))
            else -> viewModel.onAction(action)
        }
    }

    TabSignals(args, { list.animateScrollToItem(0) }, { why ->
        val pulled = why == ProfileTabRefresh.Pulled

        viewModel.onAction(if (pulled) ProfileCommentsAction.Load(true) else ProfileCommentsAction.Returned)
    }, state.page.reading)

    Box(modifier.fillMaxSize().onGloballyPositioned {
        below = (it.localToWindow(Offset(0f, it.size.height.toFloat())).y - it.boundsInWindow().bottom)
            .coerceAtLeast(0f)
    }) {
        ProfileCommentsTab(state, onAction, args.edges, list)
        NrSnackbarHost(removalNotices(state.removals,
            state.message, { viewModel.onAction(ProfileCommentsAction.MessageShown) }) { id, undo ->
            viewModel.onAction(ProfileCommentsAction.Resolve(id, undo))
        }, Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .padding(bottom = args.contentPadding.calculateBottomPadding())
            .offset { IntOffset(0, -below.roundToInt()) })
    }
}

/**
 * The comment in its chapter, where it was written. A comment past the viewer's progress opens too: the viewer chose to
 * open that chapter, and the list hides its text until revealed.
 */
private fun destination(comment: MemberCommentResponse): ProfileContentNavigation {
    val chapter = CommunityChapter(CommunityNovel(comment.novelId, comment.novelRef), comment.chapterId,
        comment.chapterRef)
    val block = comment.blockIndex.takeIf { comment.kind == MemberCommentKind.PASSAGE }

    if (comment.kind == MemberCommentKind.PASSAGE && block == null) return ProfileContentNavigation.Chapter(chapter)

    return ProfileContentNavigation.Chapter(chapter.copy(block = block, commentId = comment.id))
}

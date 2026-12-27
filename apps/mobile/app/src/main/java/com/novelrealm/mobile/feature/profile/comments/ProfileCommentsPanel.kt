package com.novelrealm.mobile.feature.profile.comments

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.ui.noticequeue.removalNotices
import com.novelrealm.mobile.feature.profile.content.ProfileContentNavigation
import com.novelrealm.mobile.feature.profile.content.ProfileTabFrame
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.content.TabSignals
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabRefresh
import com.novelrealm.mobile.feature.profile.paging.reading
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute

@Composable
fun ProfileCommentsPanel(args: ProfileTabArgs, modifier: Modifier = Modifier,
    viewModel: ProfileCommentsViewModel = viewModel(key = ProfileTabKey.viewModelKey("comments", args.member),
        factory = ProfileCommentsViewModel.factory(ProfileTabKey.of(args.member)))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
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

    val notices = removalNotices(state.removals, state.message, {
        viewModel.onAction(ProfileCommentsAction.MessageShown)
    }) { id, undo -> viewModel.onAction(ProfileCommentsAction.Resolve(id, undo)) }

    ProfileTabFrame(args, notices, modifier) { ProfileCommentsTab(state, onAction, args.edges, list) }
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

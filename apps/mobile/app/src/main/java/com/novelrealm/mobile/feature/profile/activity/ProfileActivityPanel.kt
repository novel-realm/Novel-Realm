package com.novelrealm.mobile.feature.profile.activity

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.feature.profile.content.ProfileContentNavigation
import com.novelrealm.mobile.core.ui.noticequeue.removalNotices
import com.novelrealm.mobile.feature.profile.content.ProfileTabFrame
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.content.TabSignals
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabRefresh
import com.novelrealm.mobile.feature.profile.paging.reading
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute

/** The Activity tab of a profile. */
@Composable
fun ProfileActivityPanel(args: ProfileTabArgs, modifier: Modifier = Modifier,
    viewModel: ProfileActivityViewModel = viewModel(key = ProfileTabKey.viewModelKey("activity", args.member),
        factory = ProfileActivityViewModel.factory(ProfileTabKey.of(args.member)))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val onAction: (ProfileActivityAction) -> Unit = { action ->
        when (action) {
            is ProfileActivityAction.Open -> args.navigation.open(
                action.mediaIndex?.let { ProfileContentNavigation.Media(action.post, it) }
                    ?: ProfileContentNavigation.Publication(action.post.id, action.revealed))
            is ProfileActivityAction.Edit -> args.navigation.open(ProfileContentNavigation.Edit(action.post))
            is ProfileActivityAction.OpenMember -> args.navigation.open(PublicProfileRoute(action.memberId))
            is ProfileActivityAction.OpenNovel -> args.navigation.onNovel(action.novel)
            else -> viewModel.onAction(action)
        }
    }

    TabSignals(args, { list.animateScrollToItem(0) }, { why ->
        val pulled = why == ProfileTabRefresh.Pulled

        viewModel.onAction(if (pulled) ProfileActivityAction.Load(true) else ProfileActivityAction.Returned)
    }, state.page.reading)

    val notices = removalNotices(state.removals, state.message, { onAction(ProfileActivityAction.MessageShown) }) {
        id, undo -> onAction(ProfileActivityAction.Resolve(id, undo))
    }

    ProfileTabFrame(args, notices, modifier) {
        val timeline = state.copy(memberSince = args.member.memberSinceLabel)
        ProfileActivityTab(timeline, onAction, args.contentPadding, list)
    }
}

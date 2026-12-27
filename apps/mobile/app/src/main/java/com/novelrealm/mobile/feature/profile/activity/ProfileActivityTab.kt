package com.novelrealm.mobile.feature.profile.activity

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.samePublication
import com.novelrealm.mobile.core.ui.postmenu.AuthorOptions
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.row.NrStickySection
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.feature.profile.content.TabPlaceholder
import com.novelrealm.mobile.feature.profile.paging.ProfilePageFooter

/**
 * The reviews and reading recaps of a profile on a timeline, month by month, closed by the day the member joined once
 * every publication is loaded. [list] is hoisted so that the panel can bring it back to the top.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProfileActivityTab(state: ProfileActivityUiState, onAction: (ProfileActivityAction) -> Unit,
    contentPadding: PaddingValues, list: LazyListState = rememberLazyListState()) {
    val months = state.months(LocalConfiguration.current.locales[0])
    val last = months.lastOrNull()?.posts?.lastOrNull()
    val closed = state.complete && state.memberSince != null

    LazyColumn(Modifier.fillMaxSize(), list,
        PaddingValues(bottom = NrSpace.hero + contentPadding.calculateBottomPadding())) {
        months.forEachIndexed { index, month ->
            stickyHeader(key = "month:${month.label}") { NrStickySection(month.label) }
            timeline(month.posts, state, TimelineContext(closed, index == 0, last), onAction)
        }

        if (closed && months.isNotEmpty()) item(key = "joined") { JoinedNode(state.memberSince) }

        if (state.page.empty) {
            item(key = "empty") { TabPlaceholder(Icons.Outlined.RateReview,
                stringResource(R.string.profile_activity_empty)) }
        }

        // Unkeyed: a keyed footer would hold the scroll on itself when the first page arrives above it.
        item { ProfilePageFooter(state.page) { onAction(ProfileActivityAction.Load(it)) } }
    }
}

private data class TimelineContext(val closed: Boolean, val firstMonth: Boolean, val last: SocialPostResponse?)

private fun LazyListScope.timeline(posts: List<SocialPostResponse>, state: ProfileActivityUiState,
    context: TimelineContext, onAction: (ProfileActivityAction) -> Unit) {
    items(posts, key = { it.id }) { post ->
        val span = RailSpan(above = !(context.firstMonth && post == posts.first()),
            below = post != context.last || context.closed || state.page.cursor != null)
        val place = TimelinePlace(span, state.page.opened[post.id]?.samePublication(post) == true,
            state.page.revealErrors[post.id])

        ActivityTimelineItem(post, place, TimelineEvents(
            onOpen = { revealed -> onAction(ProfileActivityAction.Open(post, revealed = revealed)) },
            onNovel = {
                post.book?.let { onAction(ProfileActivityAction.OpenNovel(CommunityNovel(it.novelId, it.novelRef))) }
            },
            onReveal = { onAction(ProfileActivityAction.Reveal(post.id)) },
            onMember = { onAction(ProfileActivityAction.OpenMember(it)) },
            author = if (!post.mine || post.deleted) null else AuthorOptions(
                { onAction(ProfileActivityAction.Edit(post)) }, { onAction(ProfileActivityAction.Delete(post)) }),
            onMedia = { onAction(ProfileActivityAction.Open(post, it)) },
        ))
    }
}

/** The end of the timeline: the month the member joined. */
@Composable
private fun JoinedNode(since: String) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = NrSpace.sm, end = NrSpace.lg),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        ActivityRail(Icons.Outlined.Cake, RailSpan(above = true, below = false))
        Muted { NrText(NrTextRole.Meta, stringResource(R.string.profile_activity_joined_message, since),
            Modifier.padding(top = NrSpace.sm)) }
    }
}

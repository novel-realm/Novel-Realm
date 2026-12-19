package com.novelrealm.mobile.feature.settings.blocked

import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.core.network.ApiResult

/** Blocked or muted members, most recent first, and any failures to restore a member. */
data class BlockedMembersUiState(
    val muted: Boolean = false,
    val members: List<MemberSummaryResponse> = emptyList(),
    val cursor: String? = null,
    val loading: Boolean = true,
    val error: ApiResult.Error? = null,
    val notices: List<MemberFeedback> = emptyList(),
) {
    val canLoadMore get() = cursor != null && !loading && error == null
    val retry get() = if (cursor == null) BlockedMembersAction.Load else BlockedMembersAction.More
}

sealed interface BlockedMembersAction {
    /** The first page again, each time the list shows, so a restriction lifted from the profile leaves it. */
    data object Load : BlockedMembersAction
    data object More : BlockedMembersAction
    data class Restore(val member: MemberSummaryResponse) : BlockedMembersAction
    data class NoticeHandled(val id: String) : BlockedMembersAction
}

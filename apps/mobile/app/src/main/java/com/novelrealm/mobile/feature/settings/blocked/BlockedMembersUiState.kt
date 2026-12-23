package com.novelrealm.mobile.feature.settings.blocked

import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.paging.over
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.core.ui.paging.NextPage

/** Blocked or muted members, most recent first, and any failures to restore a member. */
data class BlockedMembersUiState(
    val muted: Boolean = false,
    val members: List<MemberSummaryResponse> = emptyList(),
    val nextPage: NextPage = NextPage(),
    val loading: Boolean = true,
    val error: ApiResult.Error? = null,
    val notices: List<MemberFeedback> = emptyList(),
) {
    /** The server counts its pages in rows, so the page after the rows read again starts under all those shown. */
    internal fun showing(read: ListSlice<MemberSummaryResponse, String>): BlockedMembersUiState {
        val shown = read.over(ListSlice(members, nextPage.cursor), MemberSummaryResponse::id) { it.toString() }

        return copy(members = shown.items, nextPage = NextPage(shown.cursor), loading = false)
    }
}

sealed interface BlockedMembersAction {
    /** The rows shown again, each time the list shows, so a restriction lifted from the profile leaves it. */
    data object Load : BlockedMembersAction
    data object More : BlockedMembersAction
    data object RetryMore : BlockedMembersAction
    data class Restore(val member: MemberSummaryResponse) : BlockedMembersAction
    data class NoticeHandled(val id: String) : BlockedMembersAction
}

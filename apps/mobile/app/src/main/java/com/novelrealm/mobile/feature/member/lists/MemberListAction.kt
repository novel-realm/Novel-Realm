package com.novelrealm.mobile.feature.member.lists

import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback

sealed interface MemberListAction {
    data object Refresh : MemberListAction
    data object Retry : MemberListAction
    data object More : MemberListAction
    data object RefreshSummary : MemberListAction
    data class Filter(val query: String) : MemberListAction
    data class Follow(val memberId: Long) : MemberListAction
    data class Answer(val memberId: Long, val accept: Boolean) : MemberListAction
    data class RemoveFollower(val memberId: Long) : MemberListAction
    data class Mute(val memberId: Long, val muted: Boolean = true) : MemberListAction
    data class NoticeHandled(val id: String, val undo: Boolean) : MemberListAction
    data class FollowSuggestion(val memberId: Long) : MemberListAction
    data class DismissSuggestion(val memberId: Long) : MemberListAction
    data class SuggestionFailed(val feedback: MemberFeedback) : MemberListAction
}

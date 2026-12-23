package com.novelrealm.mobile.feature.inbox.overview

import com.novelrealm.client.model.SocialNoticeResponse

sealed interface InboxAction {
    data object Back : InboxAction
    data class OpenMember(val id: Long) : InboxAction
    data object Retry : InboxAction
    data object LoadMore : InboxAction
    data class ShowUnreadOnly(val unreadOnly: Boolean) : InboxAction

    /** A tap on a row, which leads to [notice], the latest of [ids]: opening it marks them all read. */
    data class Open(val notice: SocialNoticeResponse, val ids: Set<String>) : InboxAction
    data object MarkAllRead : InboxAction
    data class ChangeRead(val ids: Set<String>, val read: Boolean) : InboxAction
    data class AnswerRequest(val notice: SocialNoticeResponse, val accept: Boolean) : InboxAction
    data class NoticeHandled(val id: String, val undo: Boolean) : InboxAction
}

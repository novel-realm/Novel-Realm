package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText

internal data class NoticeHeadline(val text: UiText, val strong: List<UiText> = emptyList())

/** A notice headline is one translated sentence; the actor arguments are styled by range in the screen. */
internal fun SocialNoticeResponse.noticeHeadline(names: List<UiText>, people: Int): NoticeHeadline {
    val first = names.firstOrNull() ?: UiText.Resource(R.string.inbox_notice_someone_name)

    return when (noticeKind) {
        NoticeKind.POST_LIKE -> groupedHeadline(names, people, first,
            GroupedHeadlineResources(R.string.notification_post_like_title,
            R.string.inbox_notice_like_two_headline, R.plurals.inbox_notice_like_many_headline))
        NoticeKind.REACTION, NoticeKind.POST_COMMENT_REACTION -> groupedHeadline(names, people, first,
            GroupedHeadlineResources(R.string.inbox_notice_reaction_one_headline,
            R.string.inbox_notice_reaction_two_headline, R.plurals.inbox_notice_reaction_many_headline))
        NoticeKind.NEW_FOLLOWER -> groupedHeadline(names, people, first,
            GroupedHeadlineResources(R.string.inbox_notice_follower_one_headline,
            R.string.inbox_notice_follower_two_headline, R.plurals.inbox_notice_follower_many_headline))
        else -> actorHeadline(first)
    }
}

private fun SocialNoticeResponse.actorHeadline(first: UiText): NoticeHeadline = when (noticeKind) {
    NoticeKind.FOLLOWED_POST -> headline(if (standaloneReview) R.string.notification_followed_review_title
        else R.string.notification_followed_post_title, first)
    NoticeKind.FOLLOWED_REPLY -> headline(R.string.notification_followed_reply_title, first)
    NoticeKind.POST_MENTION -> headline(R.string.notification_post_mention_title, first)
    NoticeKind.POST_COMMENT_MENTION -> headline(R.string.notification_post_comment_mention_title, first)
    NoticeKind.POST_REPLY -> headline(R.string.notification_post_reply_title, first)
    NoticeKind.DM_REACTION -> headline(R.string.notification_dm_reaction_title, first)
    NoticeKind.DM_ACCEPTED -> headline(R.string.notification_dm_accepted_title, first)
    NoticeKind.COMMENT_REPLY, NoticeKind.POST_COMMENT_REPLY -> headline(R.string.inbox_notice_reply_headline, first)
    NoticeKind.MENTION -> headline(R.string.inbox_notice_mention_headline, first)
    NoticeKind.FOLLOW_REQUEST -> headline(R.string.inbox_notice_request_headline, first)
    NoticeKind.FOLLOW_REQUEST_ACCEPTED -> headline(R.string.inbox_notice_accepted_headline, first)
    else -> NoticeHeadline(UiText.Resource(R.string.inbox_notice_generic_headline))
}

private fun headline(id: Int, actor: UiText) = NoticeHeadline(UiText.Resource(id, listOf(actor)), listOf(actor))

private data class GroupedHeadlineResources(val one: Int, val two: Int, val many: Int)

private fun groupedHeadline(names: List<UiText>, people: Int, first: UiText,
    resources: GroupedHeadlineResources): NoticeHeadline {
    val second = names.getOrNull(1)
    val others = people - 1

    return when {
        people <= 1 -> headline(resources.one, first)
        people == 2 && second != null ->
            NoticeHeadline(UiText.Resource(resources.two, listOf(first, second)), listOf(first, second))
        else -> NoticeHeadline(UiText.Plural(resources.many, others, listOf(first, others)), listOf(first))
    }
}

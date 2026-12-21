package com.novelrealm.mobile.core.ui.notification

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText

internal data class NoticeHeadline(val text: UiText, val strong: List<UiText> = emptyList())

/** A notice headline is one translated sentence; the actor arguments are styled by range in the screen. */
internal fun noticeHeadline(kind: String, names: List<UiText>, people: Int): NoticeHeadline {
    val first = names.firstOrNull() ?: UiText.Resource(R.string.inbox_notice_someone_name)

    return when (kind) {
        "POST_REPLY" -> headline(R.string.notification_post_reply_title, first)
        "POST_LIKE" -> if (people == 1) headline(R.string.notification_post_like_title, first)
            else NoticeHeadline(UiText.Resource(R.string.notification_post_likes_title, listOf(first, people - 1)))
        "DM_REACTION" -> headline(R.string.notification_dm_reaction_title, first)
        "DM_ACCEPTED" -> headline(R.string.notification_dm_accepted_title, first)
        "COMMENT_REPLY" -> headline(R.string.inbox_notice_reply_headline, first)
        "MENTION" -> headline(R.string.inbox_notice_mention_headline, first)
        "REACTION" -> groupedHeadline(names, people, first,
            GroupedHeadlineResources(R.string.inbox_notice_reaction_one_headline,
            R.string.inbox_notice_reaction_two_headline, R.plurals.inbox_notice_reaction_many_headline))
        "NEW_FOLLOWER" -> groupedHeadline(names, people, first,
            GroupedHeadlineResources(R.string.inbox_notice_follower_one_headline,
            R.string.inbox_notice_follower_two_headline, R.plurals.inbox_notice_follower_many_headline))
        "FOLLOW_REQUEST" -> headline(R.string.inbox_notice_request_headline, first)
        "FOLLOW_REQUEST_ACCEPTED" -> headline(R.string.inbox_notice_accepted_headline, first)
        else -> NoticeHeadline(UiText.Resource(R.string.inbox_notice_generic_headline))
    }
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

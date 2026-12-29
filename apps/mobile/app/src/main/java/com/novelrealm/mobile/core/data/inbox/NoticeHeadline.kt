package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.count.namesAndOthers
import com.novelrealm.mobile.core.designsystem.count.pairOrFirst
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.avatar.name

/** One translated sentence, whose names are also in [strong], in their order: a row styles each where it finds it. */
internal data class NoticeHeadline(val text: UiText, val strong: List<UiText> = emptyList())

internal fun actorsOf(notices: List<SocialNoticeResponse>): List<AvatarIdentity> =
    notices.flatMap { listOfNotNull(it.actor, it.secondActor?.identity) }.distinctBy { it.userId ?: it.pseudo }

/** What [notices] tell, newest first: a row of the inbox may hold several that say the same, a push brings one. */
internal fun headlineOf(notices: List<SocialNoticeResponse>): NoticeHeadline {
    val lead = notices.first()
    val actors = actorsOf(notices)
    val names = actors.mapNotNull { it.name }.ifEmpty { listOf(UiText.Resource(R.string.inbox_notice_someone_name)) }
    val sentence = sharedHeadlines[lead.noticeKind] ?: return lead.actorHeadline(names.first())
    val people = peopleOf(notices, actors)
    val named = names.pairOrFirst(people)

    return NoticeHeadline(UiText.Plural(sentence, people, listOf(namesAndOthers(named, people))), named)
}

/** The sentences several people may share, whose verb agrees with how many they are. */
private val sharedHeadlines = mapOf(
    NoticeKind.REACTION to R.plurals.inbox_notice_reaction_headline,
    NoticeKind.POST_COMMENT_REACTION to R.plurals.inbox_notice_comment_like_headline,
    NoticeKind.POST_LIKE to R.plurals.inbox_notice_post_like_headline,
    NoticeKind.NEW_FOLLOWER to R.plurals.inbox_notice_follower_headline,
)

/**
 * How many people surely acted: each one named once, however often they acted that day, or the people of the largest
 * server group, which names two of them at most. The others it counts may be named by another notice of the row, so
 * they are never added up: the headline says fewer rather than people who do not exist.
 */
private fun peopleOf(notices: List<SocialNoticeResponse>, actors: List<AvatarIdentity>): Int =
    maxOf(actors.size + notices.count { it.actor == null }, notices.maxOf { it.eventCount })

private val SocialNoticeResponse.actor: AvatarIdentity?
    get() = AvatarIdentity.of(actorId, actorPseudo, actorAvatarUrl, actorDeleted)
        .takeIf { it.deleted || it.userId != null || it.name != null }

private fun SocialNoticeResponse.actorHeadline(actor: UiText): NoticeHeadline = when (noticeKind) {
    NoticeKind.FOLLOWED_POST -> headline(if (standaloneReview) R.string.notification_followed_review_title
        else R.string.notification_followed_post_title, actor)
    NoticeKind.FOLLOWED_REPLY -> headline(R.string.notification_followed_reply_title, actor)
    NoticeKind.POST_MENTION -> headline(R.string.notification_post_mention_title, actor)
    NoticeKind.POST_COMMENT_MENTION -> headline(R.string.notification_post_comment_mention_title, actor)
    NoticeKind.POST_REPLY -> headline(R.string.notification_post_reply_title, actor)
    NoticeKind.DM_REACTION -> headline(R.string.notification_dm_reaction_title, actor)
    NoticeKind.DM_ACCEPTED -> headline(R.string.notification_dm_accepted_title, actor)
    NoticeKind.COMMENT_REPLY, NoticeKind.POST_COMMENT_REPLY -> headline(R.string.inbox_notice_reply_headline, actor)
    NoticeKind.MENTION -> headline(R.string.inbox_notice_mention_headline, actor)
    NoticeKind.FOLLOW_REQUEST -> headline(R.string.inbox_notice_request_headline, actor)
    NoticeKind.FOLLOW_REQUEST_ACCEPTED -> headline(R.string.inbox_notice_accepted_headline, actor)
    else -> NoticeHeadline(UiText.Resource(R.string.inbox_notice_generic_headline))
}

private fun headline(id: Int, actor: UiText) = NoticeHeadline(UiText.Resource(id, listOf(actor)), listOf(actor))

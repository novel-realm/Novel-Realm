package com.novelrealm.mobile.feature.inbox.alerts

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.inbox.NoticeHeadline
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.inbox.actorsOf
import com.novelrealm.mobile.core.data.inbox.headlineOf
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.date.calendarDay
import java.time.ZoneId

/**
 * One row of the inbox: a notification, or the notifications of one day that say the same thing, newest first, as
 * the reactions to one comment of a chapter or the new followers.
 */
internal data class NoticeGroup(val notices: List<SocialNoticeResponse>) {
    val lead: SocialNoticeResponse get() = notices.first()
    val ids: Set<String> get() = notices.mapTo(LinkedHashSet()) { it.id }
    val read: Boolean get() = notices.all { it.read }
    val actors: List<AvatarIdentity> get() = actorsOf(notices)
    val headline: NoticeHeadline get() = headlineOf(notices)
}

/** Groups [rows] in their order, each group standing where its newest notification stood. */
internal fun groupNotices(rows: List<SocialNoticeResponse>, zone: ZoneId): List<NoticeGroup> =
    rows.groupBy { groupKey(it, zone) ?: it.id }.values.map(::NoticeGroup)

private fun groupKey(row: SocialNoticeResponse, zone: ZoneId): String? {
    val day = calendarDay(row.createdAt, zone) ?: return null

    return when {
        row.noticeKind == NoticeKind.REACTION && row.commentId != null ->
            "reaction:${row.commentKind}:${row.commentId}:$day"
        row.noticeKind == NoticeKind.NEW_FOLLOWER -> "followers:$day"
        else -> null
    }
}

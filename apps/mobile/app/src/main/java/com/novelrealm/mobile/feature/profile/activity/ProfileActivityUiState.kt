package com.novelrealm.mobile.feature.profile.activity

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.date.parseInstant
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.profile.paging.ProfilePage
import java.time.ZoneId
import java.time.format.TextStyle

/** The publications of one month, under the month's name. */
data class ActivityMonth(val label: String, val posts: List<SocialPostResponse>)

/** [memberSince] closes the timeline once its last page is loaded. */
data class ProfileActivityUiState(
    val page: ProfilePage<SocialPostResponse> = ProfilePage(),
    val memberSince: String? = null,
    val removals: List<PendingCommit<Long>> = emptyList(),
    val message: UiText? = null,
) {
    fun months(locale: java.util.Locale): List<ActivityMonth> = activityMonths(page.items, locale = locale)

    val complete: Boolean get() = (!page.loading || page.refreshing) && page.error == null && page.cursor == null
}

sealed interface ProfileActivityAction {
    data class Load(val first: Boolean) : ProfileActivityAction

    /** The member came back to the tab, which reads again the rows it shows. */
    data object Returned : ProfileActivityAction
    data class Reveal(val id: Long) : ProfileActivityAction
    data class Open(val post: SocialPostResponse, val mediaIndex: Int? = null, val revealed: Boolean = false) :
        ProfileActivityAction
    data class Edit(val post: SocialPostResponse) : ProfileActivityAction
    data class Delete(val post: SocialPostResponse) : ProfileActivityAction
    data class Resolve(val id: String, val undo: Boolean) : ProfileActivityAction
    data object MessageShown : ProfileActivityAction
    data class OpenMember(val memberId: Long) : ProfileActivityAction
    data class OpenNovel(val novel: CommunityNovel) : ProfileActivityAction
}

/** The publications grouped by the month they were published in, in the zone of the reader, the newest first. */
internal fun activityMonths(
    posts: List<SocialPostResponse>,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: java.util.Locale = java.util.Locale.getDefault(),
): List<ActivityMonth> =
    posts.groupBy { monthLabel(it.publishedAt, zone, locale) }.map { (label, month) -> ActivityMonth(label, month) }

private fun monthLabel(iso: String, zone: ZoneId, locale: java.util.Locale): String {
    val date = parseInstant(iso)?.atZone(zone)?.toLocalDate() ?: return ""
    val month = date.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    return "$month ${date.year}"
}

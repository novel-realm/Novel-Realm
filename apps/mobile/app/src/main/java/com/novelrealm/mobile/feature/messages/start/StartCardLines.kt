package com.novelrealm.mobile.feature.messages.start

import com.novelrealm.client.model.CommonNovelsResponse
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.count.namesAndOthers
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** « Vous vous suivez », « Vous suit », « Dans vos abonnements », or nothing. */
internal fun relationLine(profile: MemberProfileResponse): UiText? {
    val following = profile.member.relation == MemberRelationStatus.FOLLOWING

    return when {
        following && profile.followsYou -> UiText.Resource(R.string.messages_start_mutual_follow)
        profile.followsYou -> UiText.Resource(R.string.messages_start_follows_you)
        following -> UiText.Resource(R.string.messages_start_following)
        else -> null
    }
}

/** « Vous suit · 124 abonnés · depuis mars 2025 », each part only when the profile gives it. */
internal fun startContext(profile: MemberProfileResponse, zone: ZoneId, locale: Locale): List<UiText> {
    val followers = profile.followerCount?.let { UiText.Plural(R.plurals.messages_start_followers, it.toInt()) }
    val since = profile.memberSince?.let { runCatching { Instant.parse(it) }.getOrNull() }
        ?.let { UiText.Resource(R.string.messages_start_since,
            listOf(DateTimeFormatter.ofPattern("MMM yyyy", locale).format(it.atZone(zone)))) }

    return listOfNotNull(relationLine(profile), followers, since)
}

internal fun commonCount(count: Long): UiText = UiText.Plural(R.plurals.messages_start_common_novels, count.toInt())

/** « Shadow Slave », « Shadow Slave et Kill the Sun », « Shadow Slave, Kill the Sun et 3 autres ». */
internal fun commonTitles(common: CommonNovelsResponse): UiText =
    namesAndOthers(common.novels.map { UiText.Raw(it.title) }, common.count.toInt())

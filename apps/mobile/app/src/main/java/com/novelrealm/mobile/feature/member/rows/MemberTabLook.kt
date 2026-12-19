package com.novelrealm.mobile.feature.member.rows

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.ui.person.MemberMenuItem

/**
 * What the rows of one tab show: the items of their menu, whether “Follows you” marks a follower (never in the owner's
 * own Followers tab, where everyone does) and the message of the empty tab.
 */
internal data class MemberTabLook(private val items: List<MemberMenuItem>, val followsYouMark: Boolean,
    val empty: NrMessage) {
    fun menu(muted: Boolean) = if (muted) items.map {
        if (it == MemberMenuItem.Mute) MemberMenuItem.Unmute else it
    } else items
}

private val Visiting = listOf(MemberMenuItem.Message, MemberMenuItem.Mute, MemberMenuItem.Report)
private val Requests = listOf(MemberMenuItem.Message, MemberMenuItem.Report)

@Composable
internal fun memberTabLook(tab: MemberListTab, owner: Boolean, pseudo: String): MemberTabLook = when (tab) {
    MemberListTab.Received -> MemberTabLook(Requests, false,
        NrMessage(stringResource(R.string.member_no_pending_requests_empty), ""))
    MemberListTab.Sent -> MemberTabLook(Requests, true,
        NrMessage(stringResource(R.string.member_no_sent_requests_empty),
            stringResource(R.string.member_sent_requests_private_help)))
    MemberListTab.Known -> MemberTabLook(Visiting, true,
        NrMessage(stringResource(R.string.member_no_known_followers_empty, pseudo), ""))
    MemberListTab.Followers -> if (owner) {
        MemberTabLook(listOf(MemberMenuItem.Message, MemberMenuItem.RemoveFollower, MemberMenuItem.Mute,
            MemberMenuItem.Report), false, NrMessage(stringResource(R.string.member_no_followers_yet_empty),
            stringResource(R.string.member_no_followers_yet_help)))
    } else {
        MemberTabLook(Visiting, true,
            NrMessage(stringResource(R.string.member_no_followers_for_member_empty, pseudo), ""))
    }
    MemberListTab.Following -> MemberTabLook(Visiting, true, NrMessage(
        if (owner) stringResource(R.string.member_not_following_anyone_empty)
        else stringResource(R.string.member_not_followed_by_member_empty, pseudo), ""))
}

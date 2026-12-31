package com.novelrealm.mobile.feature.profile.overview

import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MessagingCandidateResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.block.BlockPrompt
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AlertPrompt { None, Notice, Sheet }

data class ProfileUiState(
    val profile: MemberProfileResponse? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val busy: Boolean = false,
    val savingAlerts: Boolean = false,
    val alertPrompt: AlertPrompt = AlertPrompt.None,
    val unavailable: Boolean = false,
    val preview: Boolean = false,
    val error: ApiResult.Error? = null,
    val notices: List<MemberFeedback> = emptyList(),
    val similar: Boolean = false,
    val reach: MessagingCandidateResponse? = null,
    val fromConversation: Boolean = false,
    val blocking: BlockPrompt? = null,
) {
    val alerts: FollowAlerts? get() {
        val current = profile ?: return null

        return when {
            preview || owner || current.blocked -> null
            current.member.relation != MemberRelationStatus.FOLLOWING -> null
            else -> current.member.alerts ?: FollowAlerts.POSTS
        }
    }

    internal fun chooseAlerts(open: Boolean) =
        copy(alertPrompt = if (open && alerts != null) AlertPrompt.Sheet else AlertPrompt.None)

    val owner: Boolean get() = profile?.audience == MemberAudience.OWNER
}

private fun MemberProfileResponse.afterChange(command: MemberCommand,
    relation: MemberRelationStatus?): MemberProfileResponse? {
    if (command in reloadedCommands || (command == MemberCommand.Unfollow && privateProfile)) return null

    val nextRelation = relation ?: member.relation
    val nextMuted = when (command) {
        MemberCommand.Mute -> true
        MemberCommand.Unmute -> false
        else -> muted
    }

    val safety = if (nextMuted) MemberAction.UNMUTE else MemberAction.MUTE
    val follow = followAction(nextRelation)
    val nextActions = actions.filterNot { it in relationshipActions } + listOfNotNull(safety, follow)
    val delta = accepted(nextRelation) - accepted(member.relation)

    val alerts = member.alerts.takeIf { nextRelation == MemberRelationStatus.FOLLOWING }

    return copy(member = member.copy(relation = nextRelation, muted = nextMuted, alerts = alerts), muted = nextMuted,
        actions = nextActions, followerCount = followerCount?.let { (it + delta).coerceAtLeast(0) })
}

/** What changes the profile beyond the relation: the server's next read draws it. */
private val reloadedCommands = setOf(MemberCommand.Block, MemberCommand.Unblock)

private fun MemberProfileResponse.followAction(relation: MemberRelationStatus): MemberAction? =
    when (relation) {
        MemberRelationStatus.FOLLOWING -> MemberAction.UNFOLLOW
        MemberRelationStatus.REQUESTED -> MemberAction.CANCEL_REQUEST
        MemberRelationStatus.NONE -> if (privateProfile) MemberAction.REQUEST_FOLLOW else MemberAction.FOLLOW
        else -> null
    }

private fun accepted(relation: MemberRelationStatus) = if (relation == MemberRelationStatus.FOLLOWING) 1 else 0

private val relationshipActions = setOf(MemberAction.FOLLOW, MemberAction.REQUEST_FOLLOW, MemberAction.CANCEL_REQUEST,
    MemberAction.UNFOLLOW, MemberAction.MUTE, MemberAction.UNMUTE)

internal fun ProfileUiState.afterCommand(command: MemberCommand, relation: MemberRelationStatus?): ProfileUiState {
    val followed = command == MemberCommand.Follow
    val left = command == MemberCommand.Unfollow || command == MemberCommand.CancelRequest
    val prompt = when {
        followed && relation == MemberRelationStatus.FOLLOWING -> AlertPrompt.Notice
        left || command == MemberCommand.Block -> AlertPrompt.None
        else -> alertPrompt
    }

    return copy(profile = profile?.afterChange(command, relation), loading = true, busy = false,
        unavailable = false, error = null, blocking = null, alertPrompt = prompt,
        similar = (similar || followed) && !left && command != MemberCommand.Block)
}

internal fun ProfileUiState.withAlerts(level: FollowAlerts, saving: Boolean): ProfileUiState {
    val current = profile?.takeIf { alerts != null }

    return copy(profile = current?.copy(member = current.member.copy(alerts = level)) ?: profile, savingAlerts = saving)
}

/** The confirmation of a block says why the server refused it; any other command says it in a notice. */
internal fun ProfileUiState.afterRefusal(command: MemberCommand, refusal: ApiResult.Error): ProfileUiState {
    val prompt = blocking?.takeIf { command == MemberCommand.Block }
        ?: return copy(busy = false, notices = notices + MemberFeedback(refusal))

    return copy(busy = false, blocking = prompt.copy(busy = false, error = refusal.toUiText()))
}

internal fun ProfileUiState.reported(): ProfileUiState {
    val current = profile ?: return this

    return copy(profile = current.copy(reported = true, actions = current.actions - MemberAction.REPORT))
}

internal fun ProfileUiState.muted(value: Boolean): ProfileUiState {
    val current = profile?.takeUnless { it.blocked } ?: return this
    val command = if (value) MemberCommand.Mute else MemberCommand.Unmute

    return copy(profile = current.afterChange(command, null))
}

/** The month and year a member joined, in the app locale and device zone; null when the server hides the date. */
internal fun memberSinceLabel(memberSince: String?, zone: ZoneId, locale: Locale): String? = memberSince
    ?.let { runCatching { Instant.parse(it) }.getOrNull() }
    ?.let { DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(it.atZone(zone)) }

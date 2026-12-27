package com.novelrealm.mobile.core.data.account

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.Target as ReportKind
import androidx.annotation.Keep
import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.safeApiCall
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.Serializable

/** The lists of a member: [Known] are the followers the viewer follows; [Received] and [Sent] the viewer's requests. */
@Keep
@Serializable
enum class MemberListTab { Known, Followers, Following, Received, Sent }

/** A follow, an unfollow or a cancelled request that succeeded, so every list showing [memberId] can follow it. */
data class RelationChange(val memberId: Long, val relation: MemberRelationStatus)

/** What a member sets on another: a block closes each to the other, a mute silences one for the member alone. */
enum class Restriction { Block, Mute }

/**
 * A [restriction] the server confirmed on [memberId], [active] once set and false once lifted. Whatever shows words
 * of this member follows it: the lists drop them, the discussions are read again.
 */
data class RestrictionChange(val memberId: Long, val restriction: Restriction, val active: Boolean) {
    val blocks: Boolean get() = active && restriction == Restriction.Block
}

class RelationshipRepository(private val follows: MemberFollowApi, private val safety: MemberSafetyApi,
    private val suggestionApi: MemberSuggestionApi, private val forgetRecent: (Long) -> Unit = {}) {
    private val reports = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    val reportedMembers = reports.asSharedFlow()
    private val comments = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)

    /** The comments the member has just reported: the server no longer gives them, nor the threads they opened. */
    val reportedComments = comments.asSharedFlow()
    private val postComments = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    val reportedPostComments = postComments.asSharedFlow()
    private val restricted = MutableSharedFlow<RestrictionChange>(extraBufferCapacity = CHANGE_BUFFER)
    val restrictionChanges = restricted.asSharedFlow()
    private val changes = MutableSharedFlow<RelationChange>(extraBufferCapacity = CHANGE_BUFFER)
    val relationChanges = changes.asSharedFlow()
    private val answered = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)

    /** The members whose follow request was accepted or refused, on whatever screen: it waits nowhere any more. */
    val answeredRequests = answered.asSharedFlow()
    private val hidden = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    private val unavailable = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    val unavailableProfiles = unavailable.asSharedFlow()

    /** Members no longer to suggest anywhere: unavailable, dismissed, muted or blocked from any screen. */
    val unsuggested = hidden.asSharedFlow()

    /** A blocked or vanished reader leaves searches, lists and local shortcuts, wherever the block took place. */
    suspend fun profileUnavailable(memberId: Long) {
        forgetRecent(memberId)
        hidden.emit(memberId)
        unavailable.emit(memberId)
    }

    suspend fun readers(tab: MemberListTab, memberId: Long, query: String, cursor: String?) = safeApiCall {
        when (tab) {
            MemberListTab.Known -> follows.knownFollowers(memberId, query, cursor)
            MemberListTab.Followers -> follows.followers(memberId, query, cursor)
            MemberListTab.Following -> follows.following(memberId, query, cursor)
            MemberListTab.Received -> follows.requests(query, cursor)
            MemberListTab.Sent -> follows.sentRequests(query, cursor)
        }
    }

    suspend fun search(query: String, cursor: String?) = safeApiCall { follows.search(query, cursor) }

    suspend fun suggestions(cursor: String?) = safeApiCall { suggestionApi.suggestions(cursor) }

    internal val postSuggestions: suspend (String) -> ApiResult<List<MentionSuggestionResponse>> = { query ->
        safeApiCall { suggestionApi.postMentionSuggestions(query) }
    }

    suspend fun similar(memberId: Long) = safeApiCall { suggestionApi.similar(memberId) }

    suspend fun dismiss(memberId: Long) = safeApiCall { suggestionApi.dismiss(memberId) }.also {
        if (it is ApiResult.Success) hidden.tryEmit(memberId)
    }

    suspend fun restricted(cursor: String?, muted: Boolean) = safeApiCall {
        if (muted) safety.mutes(cursor) else safety.blocks(cursor)
    }

    suspend fun requestSummary() = safeApiCall { follows.requestSummary() }

    suspend fun change(memberId: Long, command: MemberCommand) = safeApiCall {
        when (command) {
            MemberCommand.Follow -> follows.follow(memberId).relation
            MemberCommand.Unfollow, MemberCommand.CancelRequest -> {
                follows.unfollow(memberId)
                MemberRelationStatus.NONE
            }
            else -> {
                moderate(follows, safety, memberId, command)
                null
            }
        }
    }.also { result ->
        val relation = result.dataOrNull()

        if (relation != null) changes.tryEmit(RelationChange(memberId, relation))

        if (result is ApiResult.Success) {
            if (command == MemberCommand.Accept || command == MemberCommand.Refuse) answered.emit(memberId)

            announceRestriction(memberId, command)
        }
    }

    private suspend fun announceRestriction(memberId: Long, command: MemberCommand) {
        val change = command.restrictionOn(memberId) ?: return

        restricted.emit(change)

        when {
            change.blocks -> profileUnavailable(memberId)
            change.active -> hidden.emit(memberId)
        }
    }

    suspend fun report(id: Long, reason: ReportReason, kind: ReportKind = ReportKind.MEMBER) = safeApiCall {
        val request = SocialReportRequest(reasonCode = reason)

        if (kind == ReportKind.MEMBER) {
            safety.reportMember(id, request)
            reports.emit(id)
        } else if (kind == ReportKind.REPLY) {
            safety.reportPostComment(id, request)
            postComments.emit(id)
        } else {
            safety.reportContribution(kind, id, request)

            if (kind == ReportKind.CHAPTER_COMMENT || kind == ReportKind.PASSAGE_COMMENT) comments.emit(id)
        }
    }

    private companion object {
        const val CHANGE_BUFFER = 16
    }
}

private fun MemberCommand.restrictionOn(memberId: Long): RestrictionChange? = when (this) {
    MemberCommand.Block -> RestrictionChange(memberId, Restriction.Block, active = true)
    MemberCommand.Unblock -> RestrictionChange(memberId, Restriction.Block, active = false)
    MemberCommand.Mute -> RestrictionChange(memberId, Restriction.Mute, active = true)
    MemberCommand.Unmute -> RestrictionChange(memberId, Restriction.Mute, active = false)
    else -> null
}

/** The commands that restrict a member or answer their follow, which change no relation the viewer holds. */
private suspend fun moderate(follows: MemberFollowApi, safety: MemberSafetyApi, memberId: Long,
    command: MemberCommand) {
    when (command) {
        MemberCommand.Mute -> safety.mute(memberId)
        MemberCommand.Unmute -> safety.unmute(memberId)
        MemberCommand.Block -> safety.block(memberId)
        MemberCommand.Unblock -> safety.unblock(memberId)
        MemberCommand.Accept -> follows.accept(memberId)
        MemberCommand.Refuse -> follows.refuse(memberId)
        MemberCommand.RemoveFollower -> follows.removeFollower(memberId)
        else -> error("Expected a moderation command")
    }
}

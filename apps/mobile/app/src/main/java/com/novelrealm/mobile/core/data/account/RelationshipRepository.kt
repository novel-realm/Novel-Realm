package com.novelrealm.mobile.core.data.account

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.Target as ReportKind
import androidx.annotation.Keep
import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.model.MemberRelationStatus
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

data class MuteChange(val memberId: Long, val muted: Boolean)

class RelationshipRepository(private val follows: MemberFollowApi, private val safety: MemberSafetyApi,
    private val suggestionApi: MemberSuggestionApi, private val forgetRecent: (Long) -> Unit = {}) {
    private val reports = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    val reportedMembers = reports.asSharedFlow()
    private val mutes = MutableSharedFlow<MuteChange>(extraBufferCapacity = CHANGE_BUFFER)
    val muteChanges = mutes.asSharedFlow()
    private val changes = MutableSharedFlow<RelationChange>(extraBufferCapacity = CHANGE_BUFFER)
    val relationChanges = changes.asSharedFlow()
    private val hidden = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    private val unavailable = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    val unavailableProfiles = unavailable.asSharedFlow()

    /** A confirmed block removes the member's posts too. A closed account keeps its contributions. */
    private val blocks = MutableSharedFlow<Long>(extraBufferCapacity = CHANGE_BUFFER)
    val blockedMembers = blocks.asSharedFlow()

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

        if (result is ApiResult.Success) announceRestriction(memberId, command)
    }

    private suspend fun announceRestriction(memberId: Long, command: MemberCommand) {
        when (command) {
            MemberCommand.Block -> {
                blocks.emit(memberId)
                profileUnavailable(memberId)
            }
            MemberCommand.Mute, MemberCommand.Unmute -> {
                val muted = command == MemberCommand.Mute
                mutes.emit(MuteChange(memberId, muted))

                if (muted) hidden.emit(memberId)
            }
            else -> Unit
        }
    }

    suspend fun report(id: Long, reason: ReportReason, kind: ReportKind = ReportKind.MEMBER) = safeApiCall {
        val request = SocialReportRequest(reasonCode = reason)

        if (kind == ReportKind.MEMBER) {
            safety.reportMember(id, request)
            reports.emit(id)
        } else {
            safety.reportContribution(kind, id, request)
        }
    }

    private companion object {
        const val CHANGE_BUFFER = 16
    }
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

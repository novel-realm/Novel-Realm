package com.novelrealm.mobile.feature.messages.reaction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount
import com.novelrealm.mobile.core.ui.emoji.reaction.ReactionStackPill
import com.novelrealm.mobile.core.ui.emoji.reaction.StackStyle
import com.novelrealm.mobile.core.ui.emoji.reaction.reactionDiameter
import com.novelrealm.mobile.core.ui.emoji.reaction.topReactions

/** The reactions of a message counted by emoji, the reader's own marked. */
internal fun DirectMessageResponse.reactionCounts(peerId: Long): List<ReactionCount> =
    reactions.groupBy { it.emoji }.map { (emoji, rows) ->
        ReactionCount(emoji, rows.size.toLong(), rows.any { it.userId != peerId })
    }

/** Who reacted, for the sheet: the other member by name, the reader as « Vous ». */
internal fun DirectMessageResponse.reactors(peer: DirectMemberResponse, me: DirectMemberResponse?, meLabel: String):
    List<ReactorResponse> = reactions.map { reaction ->

    if (reaction.userId == peer.id) ReactorResponse(avatarUrl = peer.avatarUrl, emoji = reaction.emoji, mine = false,
        pseudo = peer.pseudo, userId = peer.id, authorDeleted = peer.deleted)
    else ReactorResponse(avatarUrl = me?.avatarUrl, emoji = reaction.emoji, mine = true,
        pseudo = meLabel, userId = me?.id ?: reaction.userId)
}

/** The pill of a bubble's reactions, cut out of the bubble by a ring of the page; a tap lists who reacted. */
@Composable
internal fun MessageReactionPill(counts: List<ReactionCount>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    if (counts.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val style = StackStyle(colors.onSurface, colors.surfaceContainerHigh,
        showCount = counts.sumOf { it.count } > topReactions(counts).size)

    NrSurface(NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.pill,
        border = BorderStroke(NrLayout.focusStroke, colors.background)), modifier) {
        ReactionStackPill(counts, style, { onOpen() }, Modifier.height(reactionDiameter() + NrSpace.xs))
    }
}

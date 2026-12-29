package com.novelrealm.mobile.feature.messages.reaction

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.raisedColor
import com.novelrealm.mobile.core.designsystem.keyboard.rememberSheetAnchor
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrEmojiGeometry
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceTint
import com.novelrealm.mobile.core.designsystem.surface.overlapping
import com.novelrealm.mobile.core.designsystem.surface.ringed
import com.novelrealm.mobile.core.designsystem.text.NrEmojiType
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount
import com.novelrealm.mobile.core.ui.emoji.reaction.ReactionTotal
import com.novelrealm.mobile.core.ui.emoji.reaction.topReactions

/** The width of an emoji for a type size of one. */
private const val EMOJI_ADVANCE = 1.25f
private val EmojiCell = NrEmojiGeometry.badgeCell
private val DiscInset = NrEmojiGeometry.badgeInset
private val RowInset = DiscInset * 2

/** The reactions of a message counted by emoji, the reader's own marked. */
internal fun DirectMessageResponse.reactionCounts(peerId: Long): List<ReactionCount> =
    reactions.groupBy { it.emoji }.map { (emoji, rows) ->
        ReactionCount(emoji, rows.size.toLong(), rows.any { it.userId != peerId })
    }

/** Who reacted, for the sheet. [meLabel] stands for the reader until their own name is known. */
internal fun DirectMessageResponse.reactors(peer: DirectMemberResponse, me: DirectMemberResponse?, meLabel: String):
    List<ReactorResponse> = reactions.map { reaction ->

    if (reaction.userId == peer.id) ReactorResponse(avatarUrl = peer.avatarUrl, emoji = reaction.emoji, mine = false,
        pseudo = peer.pseudo, userId = peer.id, authorDeleted = peer.deleted)
    else ReactorResponse(avatarUrl = me?.avatarUrl, emoji = reaction.emoji, mine = true,
        pseudo = me?.pseudo ?: meLabel, userId = me?.id ?: reaction.userId)
}

/**
 * The reactions of a message over the foot of its bubble, which a ring of the page cuts out: a disc for one emoji,
 * longer for several. A tap lists who reacted.
 */
@Composable
internal fun MessageReactionBadge(counts: List<ReactionCount>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    if (counts.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val anchor = rememberSheetAnchor(onOpen)
    val top = topReactions(counts)
    val counted = counts.sumOf { it.count } > top.size
    val inset = if (counted || top.size > 1) RowInset else DiscInset

    NrSurface(NrSurfaceSpec(shape = NrShape.pill, tint = NrSurfaceTint(raisedColor(), colors.onSurface)),
        modifier.overlapping(NrEmojiGeometry.badgeOverlap).ringed(colors.background)) {
        Row(anchor.modifier.clickable(onClickLabel = stringResource(R.string.ui_reactions_title),
            role = Role.Button, onClick = anchor.open).padding(inset, DiscInset),
            verticalAlignment = Alignment.CenterVertically) {
            top.forEach { BadgeEmoji(it.emoji) }

            if (counted) ReactionTotal(counts, colors.onSurface)
        }
    }
}

/** The square cell grows with the text of the phone, so that the disc stays round. */
@Composable
private fun BadgeEmoji(emoji: String) {
    val style = NrEmojiType.badge
    val cell = with(LocalDensity.current) { maxOf(EmojiCell, style.fontSize.toDp() * EMOJI_ADVANCE) }

    Box(Modifier.sizeIn(minWidth = cell, minHeight = cell), Alignment.Center) {
        NrText(NrTextRole.Inherit, emoji, options = NrTextOptions(style = style))
    }
}

package com.novelrealm.mobile.feature.profile.activity

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.shown.asArticle
import com.novelrealm.mobile.core.data.publication.textToCopy
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.activity.PostBody
import com.novelrealm.mobile.core.ui.activity.PostBookCard
import com.novelrealm.mobile.core.ui.activity.PostMediaActions
import com.novelrealm.mobile.core.ui.activity.PostModerationLabel
import com.novelrealm.mobile.core.ui.activity.editLabel
import com.novelrealm.mobile.core.designsystem.count.compactCount
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import com.novelrealm.mobile.core.ui.postcaption.PostVeil
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.core.ui.postmenu.AuthorOptions
import com.novelrealm.mobile.core.ui.postmenu.AuthorPostSheet
import com.novelrealm.mobile.feature.profile.paging.ProfileRevealError
import com.novelrealm.mobile.feature.profile.paging.rememberProfileReveal

/** What an item of the timeline does: open the publication, as revealed here, open its novel, reveal it. */
internal data class TimelineEvents(val onOpen: (revealed: Boolean) -> Unit, val onNovel: () -> Unit,
    val onReveal: () -> Unit, val onMedia: (Int) -> Unit, val onMember: (Long) -> Unit,
    val author: AuthorOptions? = null, val menu: (() -> Unit)? = null)

/** Where an item stands on the rail; [opened] when the server opened it as it is, [revealError] when it could not. */
internal data class TimelinePlace(val span: RailSpan, val opened: Boolean = false,
    val revealError: ApiResult.Error? = null)

/** A review or a reading recap on the timeline of a profile. */
@Composable
internal fun ActivityTimelineItem(post: SocialPostResponse, place: TimelinePlace, events: TimelineEvents,
    modifier: Modifier = Modifier) {
    var unveiled by rememberProfileReveal(post.id, post.spoiler, post.updatedAt)
    val revealed = unveiled || place.opened
    val veil = post.postVeil(revealed)
    val reveal: () -> Unit = {
        unveiled = true

        if (veil == NrVeilReason.Beyond) events.onReveal()
    }

    var choosing by rememberSaveable(post.id) { mutableStateOf(false) }
    val menu: (() -> Unit)? = if (events.author == null) null else ({ choosing = true })

    NrSheetPresence(events.author.takeIf { choosing }, { choosing = false }) { author, exit ->
        AuthorPostSheet(post, post.textToCopy, author, exit)
    }

    Box(modifier.fillMaxWidth().combinedClickable(onLongClick = menu,
        onLongClickLabel = stringResource(R.string.ui_post_actions_description), onClick = { events.onOpen(revealed) })
        .padding(start = NrSpace.sm, end = NrSpace.lg)) {
        Box(Modifier.matchParentSize()) { ActivityRail(post.kindIcon, place.span) }
        Column(Modifier.fillMaxWidth().padding(start = RailWidth + NrSpace.md, top = NrSpace.sm, bottom = NrSpace.xl),
            verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            val publication = stringResource(post.kindLabel)
            val relativeTime = relativeTimeLabel(post.publishedAt).resolve()
            Muted { NrText(NrTextRole.Meta, "$publication · $relativeTime" + post.editLabel()) }

            PostModerationLabel(post)
            TimelinePublication(post, veil, events.copy(onReveal = reveal, menu = menu), place.revealError)
            PostBookCard(post, veil, events.onNovel)

            if (veil == null) Reception(post)
        }
    }
}

@Composable
private fun TimelinePublication(post: SocialPostResponse, veil: NrVeilReason?, events: TimelineEvents,
    revealError: ApiResult.Error?) {
    if (veil != null) {
        PostVeil(veil, events.onReveal)
        ProfileRevealError(revealError)
    } else {
        val display = remember(post) { post.asArticle() }

        Column { PostBody(display, PostMediaActions(events.onMedia, menu = events.menu, member = events.onMember)) }
    }
}

/** The hearts and the replies the publication received; nothing when it received none. */
@Composable
private fun Reception(post: SocialPostResponse) {
    if (post.reactionCount == 0L && post.replyCount == 0L) return

    Muted {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            if (post.reactionCount > 0) Counter(Icons.Outlined.FavoriteBorder, post.reactionCount,
                R.plurals.profile_like_count)

            if (post.replyCount > 0) Counter(Icons.Outlined.ChatBubbleOutline, post.replyCount,
                R.plurals.profile_reply_count)
        }
    }
}

@Composable
private fun Counter(icon: ImageVector, count: Long, @androidx.annotation.PluralsRes label: Int) {
    val description = pluralStringResource(label, count.toInt(), count.toInt())
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        NrIcon(NrIconSpec(icon, description), Modifier.size(NrSize.iconMeta))
        NrText(NrTextRole.Meta, compactCount(count))
    }
}

@Composable
internal fun Muted(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant, content = content)

private val SocialPostResponse.kindLabel: Int get() = when {
    attachmentDeleted -> R.string.profile_activity_publication_label
    kind == SocialPostKind.REVIEW -> R.string.profile_activity_review_label
    kind == SocialPostKind.QUOTE -> R.string.profile_activity_quote_label
    else -> R.string.profile_activity_publication_label
}

private val SocialPostResponse.kindIcon: ImageVector get() =
    if (kind == SocialPostKind.REVIEW && !attachmentDeleted) Icons.Outlined.RateReview else Icons.Outlined.AutoStories

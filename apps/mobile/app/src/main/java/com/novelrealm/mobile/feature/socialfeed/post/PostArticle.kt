package com.novelrealm.mobile.feature.socialfeed.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.activity.AVATAR
import com.novelrealm.mobile.core.ui.activity.ArticleEvents
import com.novelrealm.mobile.core.ui.activity.PostActionRow
import com.novelrealm.mobile.core.ui.activity.PostActionScale
import com.novelrealm.mobile.core.ui.activity.PostAvatar
import com.novelrealm.mobile.core.ui.activity.PostModerationLabel
import com.novelrealm.mobile.core.ui.activity.PostBody
import com.novelrealm.mobile.core.ui.activity.PostBookCard
import com.novelrealm.mobile.core.ui.activity.PostDeletionLabel
import com.novelrealm.mobile.core.ui.activity.PostVeil
import com.novelrealm.mobile.core.ui.activity.bookCard
import com.novelrealm.mobile.core.ui.activity.postVeil
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.avatar.profileLink
import com.novelrealm.mobile.core.ui.date.fullTimeLabel
import com.novelrealm.mobile.core.ui.date.rememberDatePatterns

/**
 * The post a page is about, as X shows a post on its own: the author, the words in the larger size, never cut and
 * selectable, the media across the page, the card of its book, the full date, the actions, and the one line that parts
 * it from the replies. A veiled post keeps its author, its book and its actions, and says its replies are veiled with
 * it.
 */
@Composable
internal fun FocusedPost(post: SocialPostResponse, events: ArticleEvents,
    veil: NrVeilReason? = post.postVeil(revealed = false)) {
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = NrSpace.lg, end = NrSpace.lg, top = NrSpace.md)) {
            FocusedHeader(post, events)
            PostModerationLabel(post, Modifier.padding(top = NrSpace.sm))
            FocusedBody(post, events, veil)

            post.bookCard()?.let { book ->
                PostBookCard(book, post.content?.rating, events.book, Modifier.padding(top = NrSpace.md))
            }

            fullTimeLabel(post.publishedAt, rememberDatePatterns()).resolve().takeIf { it.isNotEmpty() }?.let {
                NrText(NrTextRole.Meta, it, Modifier.padding(top = NrSpace.md))
            }

            Box(Modifier.padding(top = NrSpace.sm)) { PostActionRow(post, events, scale = PostActionScale.Focused) }
        }

        NrDivider()
    }
}

@Composable
private fun FocusedBody(post: SocialPostResponse, events: ArticleEvents, veil: NrVeilReason?) {
    val inset = Modifier.padding(top = NrSpace.md)

    if (veil != null) {
        PostVeil(veil, events.reveal, inset)
        NrText(NrTextRole.Meta,
            stringResource(com.novelrealm.mobile.R.string.feed_hidden_replies_message),
            Modifier.padding(top = NrSpace.xs))
    } else if (!post.deleted) {
        SelectionContainer(inset) { Column { PostBody(post, events.attachments, focused = true) } }
    }
}

@Composable
private fun FocusedHeader(post: SocialPostResponse, events: ArticleEvents) {
    if (post.deleted) return PostDeletionLabel(post)

    val colors = materialAppearance().colors
    val author = post.author.identity

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        PostAvatar(post, AVATAR, events.author)
        NrText(NrTextRole.FocusName, author.displayName(),
            Modifier.weight(1f, fill = false).clip(NrShape.small).profileLink(author, events.author),
            NrTextOptions(color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis))
    }
}

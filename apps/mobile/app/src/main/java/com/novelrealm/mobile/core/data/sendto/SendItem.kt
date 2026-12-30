package com.novelrealm.mobile.core.data.sendto

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import kotlinx.serialization.Serializable

/** [Post.card] preserves the selected image while a shared post is waiting for its server response. */
@Serializable
internal sealed interface SendItem {
    val picture: CardSource? get() = when (this) {
        is Share -> CardSource.of(card, print)
        is Post -> card
    }

    @Serializable
    data class Share(val card: MessageShareResponse, val print: CardPrint? = null) : SendItem

    @Serializable
    data class Post(val post: MessagePostResponse, val card: CardSource? = null) : SendItem

    companion object {
        /** A quote of the member's own, or null while the server does not know it. */
        fun quote(source: CardSource): SendItem? = source.messageShare()?.let { Share(it, source.print) }

        /** The post [id] by the card it shows: its bubble has the words until the server answers with the post. */
        fun card(id: Long, card: ShownCard): SendItem = Post(MessagePostResponse(
            postId = id,
            available = true,
            author = card.author?.let {
                DirectMemberResponse(id = it.id, pseudo = it.pseudo, avatarUrl = it.avatarUrl, deleted = it.deleted)
            },
            excerpt = card.source.passage.original,
            thumbnailUrl = null,
            bookTitle = card.source.passage.novel,
            spoilerHidden = false,
            spoiler = false,
        ), card.source)

        /** A post as its bubble will show it, read from what the Fil already holds. */
        fun post(post: SocialPostResponse): SendItem = Post(MessagePostResponse(
            postId = post.id,
            available = true,
            author = post.author.identity.let {
                DirectMemberResponse(id = post.author.id, pseudo = it.pseudo.orEmpty(),
                    avatarUrl = it.avatarUrl, deleted = it.deleted)
            },
            excerpt = null,
            thumbnailUrl = null,
            bookTitle = post.book?.title,
            spoilerHidden = post.spoilerHidden,
            spoiler = post.spoiler,
            post = post,
        ))
    }
}

package com.novelrealm.mobile.core.data.sendto

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.ui.avatar.identity
import kotlinx.serialization.Serializable

/** The preview and delivery carry the same item. */
@Serializable
internal sealed interface SendItem {
    val picture: CardSource? get() = when (this) {
        is Share -> CardSource.of(card, print)
        is Post -> null
    }

    @Serializable
    data class Share(val card: MessageShareResponse, val print: CardPrint? = null,
        val quoteMessageId: Long? = null) : SendItem

    @Serializable
    data class Post(val post: MessagePostResponse) : SendItem

    companion object {
        /** A quote of the member's own, or null while the server does not know it. */
        fun quote(source: CardSource): SendItem? = source.messageShare()?.let { Share(it, source.print) }

        /** The publication grants access to this print even after its private quote is gone. */
        fun card(id: Long, source: CardSource): SendItem =
            Share(source.passage.messageShare(source.quoteId).copy(quotePostId = id), source.print)

        /** The source message grants access to its print. Only its id goes back to the server. */
        fun message(id: Long, source: CardSource): SendItem =
            Share(source.passage.messageShare(source.quoteId).copy(spoiler = source.spoiler), source.print,
                quoteMessageId = id)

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

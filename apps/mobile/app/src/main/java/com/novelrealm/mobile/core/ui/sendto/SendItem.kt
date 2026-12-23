package com.novelrealm.mobile.core.ui.sendto

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.ui.avatar.identity
import kotlinx.serialization.Serializable

/** What « Envoyer en message » sends: a novel, a chapter or a quote as its card, or a post of the Fil. */
@Serializable
internal sealed interface SendItem {
    @Serializable
    data class Share(val card: MessageShareResponse) : SendItem

    @Serializable
    data class Post(val post: MessagePostResponse) : SendItem

    companion object {
        /** A post as its bubble will show it, read from what the Fil already holds. */
        fun post(post: SocialPostResponse): SendItem = Post(MessagePostResponse(
            postId = post.id,
            available = true,
            author = post.author.identity.let {
                DirectMemberResponse(id = post.author.id, pseudo = it.pseudo.orEmpty(),
                    avatarUrl = it.avatarUrl, deleted = it.deleted)
            },
            excerpt = post.excerpt(),
            thumbnailUrl = post.content?.media?.firstOrNull()?.url ?: post.content?.card?.photoUrl,
            bookTitle = post.book?.title,
            spoilerHidden = post.spoilerHidden,
            spoiler = post.spoiler,
            quoted = post.quoted,
        ))
    }
}

/** Without a word of its author, a post shows the quote it carries. */
private val SocialPostResponse.quoted: Boolean get() = content?.text.isNullOrBlank() && content?.quotedText != null

/** The author's words, else the quote, else the review, on one line, as the server folds them. */
private fun SocialPostResponse.excerpt(): String? {
    val words = if (quoted) content?.quotedText else content?.text?.takeIf { it.isNotBlank() } ?: content?.reviewText

    return words?.replace(Blanks, " ")?.trim()?.takeIf { it.isNotEmpty() }
}

private val Blanks = Regex("\\s+")

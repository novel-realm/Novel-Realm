package com.novelrealm.mobile.core.data.publication

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.library.toggle.BookLibrary
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.passage.printedQuote
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.session.SessionScoped
import java.util.concurrent.atomic.AtomicReference

class PostViewer(
    val relationships: RelationshipRepository,
    val members: MemberRepository,
    val library: BookLibrary.Factory? = null,
    private val notifications: NotificationRepository? = null,
) : SessionScoped {
    private val opening = AtomicReference<SocialPostResponse?>()

    internal fun preview(post: SocialPostResponse) = opening.set(post)

    internal fun takePreview(id: Long): SocialPostResponse? = opening.getAndSet(null)?.takeIf { it.id == id }

    override fun onSessionStarted(account: AccountKey) = onSessionEnded()

    override fun onSessionEnded() = opening.set(null)

    suspend fun markRead(postId: Long) {
        notifications?.readTarget("POST", postId)
    }
}

/** The post menu copies the caption first. Only an uncaptioned card needs its print decoded. */
internal val SocialPostResponse.textToCopy: String?
    get() = content?.run { text ?: printedQuote ?: reviewText }

// An older reveal cannot open a newly marked post or one moved to another chapter.
internal fun SocialPostResponse.samePublication(other: SocialPostResponse): Boolean =
    id == other.id && updatedAt == other.updatedAt && deleted == other.deleted &&
        attachmentDeleted == other.attachmentDeleted &&
        author.id == other.author.id && author.deleted == other.author.deleted && takenDown == other.takenDown &&
        spoiler == other.spoiler && book?.novelId == other.book?.novelId && book?.chapterId == other.book?.chapterId

/** Keep the words and chapter title the member opened, with the latest counts and permissions. */
internal fun SocialPostResponse.withRevealedContent(open: SocialPostResponse?): SocialPostResponse {
    if (open == null || open.spoilerHidden) return this

    return if (spoilerHidden && samePublication(open)) {
        copy(content = open.content, book = open.book ?: book, spoilerHidden = false)
    } else this
}

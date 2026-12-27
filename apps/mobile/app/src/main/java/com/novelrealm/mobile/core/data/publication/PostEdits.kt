package com.novelrealm.mobile.core.data.publication

import com.novelrealm.client.model.MentionResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.UpdateSocialPostRequest
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.communitybook.OpenedBook
import com.novelrealm.mobile.core.data.communitypick.LinkAnswer
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.composer.ComposerDraftStore
import com.novelrealm.mobile.core.data.composer.DraftBook
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.ui.activity.photos
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.gif.attachedGif
import com.novelrealm.mobile.core.ui.link.unlinkedNovelText
import com.novelrealm.mobile.core.ui.mention.writtenHandles
import com.novelrealm.mobile.core.ui.postmenu.editable

/** Editing uses the original media and server ids even on a phone that has never opened this book. */
internal class PostEdits(
    private val posts: SocialPublicationRepository,
    private val open: suspend (CommunityBook) -> OpenedBook?,
    private val link: suspend (Long, Long?) -> LinkAnswer,
) {
    suspend fun draft(post: SocialPostResponse, drafts: ComposerDraftStore): PostDraft? {
        if (!post.editable || !drafts.owns(post)) return null

        val content = checkNotNull(post.content)
        val book = post.book
        val card = content.quoteId?.let { id -> CardSource.of(post)?.let { DraftCard(id, it) } }
        val review = if (book != null && content.rating != null) {
            DraftReview(book.novelId, content.rating, content.reviewText, book.title, book.coverImageUrl, book.author)
        } else null

        val original = PostDraft(text = content.text.orEmpty(), spoiler = post.spoiler,
            mentions = content.mentions.writtenHandles(),
            card = card, reviewId = content.reviewId, review = review, gif = content.gif?.attachedGif(),
            images = content.photos.map { DraftImage(resolveImageUrl(it.url).orEmpty(), it.width, it.height,
                it.alt.orEmpty()) }, book = book?.takeIf { post.kind == SocialPostKind.NOTE }?.selection())

        return drafts.resume(post, original).takeIf { drafts.owns(post) }
    }

    private suspend fun PostBookResponse.selection(): DraftBook {
        val novel = CommunityNovel(novelId, novelRef)
        val local = open(novel) as? OpenedBook.Novel
        val chapter = chapterId?.let { open(CommunityChapter(novel, it, chapterRef)) as? OpenedBook.Chapter }

        return DraftBook(title, coverImageUrl, local?.novelId ?: 0L, chapter?.chapterId, novelId,
            serverChapterId = chapterId, wholeNovel = chapterId == null, author = author,
            chapterTitle = chapterTitle ?: chapterRef?.title,
            chapterNumber = displayNumber?.toDouble())
    }

    suspend fun save(post: SocialPostResponse, draft: PostDraft, drafts: ComposerDraftStore): UiText? {
        if (!drafts.owns(post)) return null

        val session = posts.reportReceipts.session
        val request = draft.revision(post)
        val pending = post.preview(draft, request)
        posts.announce(PostChange.Edited(pending, pending = true))

        val selection = draft.book?.takeIf { post.kind == SocialPostKind.NOTE }
        val answer = selection?.takeIf { it.needsLink }?.let { link(it.localNovelId, it.veilingChapterId) }

        return when {
            session !== posts.reportReceipts.session || !drafts.owns(post) -> null
            answer != null && answer.book == null -> {
                posts.announce(PostChange.Edited(post))
                unlinkedNovelText(answer.standing.refused)
            }
            else -> submit(post, request.linked(answer?.book), drafts)
        }
    }

    private suspend fun submit(post: SocialPostResponse, request: UpdateSocialPostRequest,
        drafts: ComposerDraftStore): UiText? {
        val session = posts.reportReceipts.session
        val result = safeApiCall { posts.socialPublication.updateSocialPost(post.id, request) }

        if (session !== posts.reportReceipts.session || !drafts.owns(post)) return null

        return when (result) {
            is ApiResult.Error -> {
                posts.announce(PostChange.Edited(post))
                result.toUiText()
            }
            is ApiResult.Success -> {
                drafts.discardEdit()
                posts.announce(PostChange.Edited(result.data))
                null
            }
        }
    }
}

private val DraftBook.needsLink: Boolean
    get() = serverNovelId == null || !wholeNovel && serverChapterId == null

private fun UpdateSocialPostRequest.linked(book: LinkedBook?): UpdateSocialPostRequest =
    if (book == null) this else copy(novelId = book.serverNovelId, chapterId = book.serverChapterId)

private fun PostDraft.revision(post: SocialPostResponse): UpdateSocialPostRequest {
    val locked = post.book.takeUnless { post.kind == SocialPostKind.NOTE }

    return UpdateSocialPostRequest(text = text.trim().ifBlank { null }, spoiler = spoiler,
        mentionedUserIds = mentions.keys.toList(),
        novelId = locked?.novelId ?: book?.serverNovelId,
        chapterId = locked?.chapterId ?: book?.serverChapterId)
}

private fun SocialPostResponse.preview(draft: PostDraft, edit: UpdateSocialPostRequest): SocialPostResponse {
    val names = draft.mentions.map { (id, handle) -> MentionResponse(handle, handle, id) }
    val selection = draft.book
    val heading = when {
        kind != SocialPostKind.NOTE -> book
        selection == null || edit.novelId == null -> null
        !selection.needsLink && book?.novelId == edit.novelId && book.chapterId == edit.chapterId -> book
        else -> PostBookResponse(selection.author, edit.chapterId, null, null,
            selection.chapterTitle, coverImageUrl = selection.cover, novelId = edit.novelId, novelRef = null,
            title = selection.title, chapterSourceNumber = selection.chapterNumber?.toBigDecimal(),
            chapterUnnumbered = !selection.wholeNovel && selection.chapterNumber == null)
    }

    return copy(content = content?.copy(text = edit.text, mentions = names), book = heading, spoiler = draft.spoiler,
        edited = true)
}

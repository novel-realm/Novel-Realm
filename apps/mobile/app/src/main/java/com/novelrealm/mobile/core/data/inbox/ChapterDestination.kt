package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel

private const val CHAPTER_COMMENT = "CHAPTER_COMMENT"
private const val PASSAGE_COMMENT = "PASSAGE_COMMENT"

/**
 * The chapter a notification opens in the reader, by its locators, and the comment to show highlighted there: in the
 * « Commentaires » of its passage, or in the discussion under the chapter when the comment has no passage. Chapter and
 * passage comment IDs can overlap, so the comment comes with its place.
 */
internal fun notificationDestination(notice: SocialNoticeResponse): CommunityChapter? {
    val novel = notice.novelId
    val chapter = notice.chapterId

    if (novel == null || chapter == null) return null

    val base = CommunityChapter(CommunityNovel(novel, notice.novelRef), chapter, notice.chapterRef)

    return when (notice.kind) {
        "MENTION", "REACTION", "COMMENT_REPLY" -> base.commentTarget(notice)
        else -> null
    }
}

private fun CommunityChapter.commentTarget(notice: SocialNoticeResponse): CommunityChapter? {
    val id = notice.commentId ?: return null

    return when (notice.commentKind) {
        CHAPTER_COMMENT -> copy(commentId = id, openComments = true)
        PASSAGE_COMMENT -> notice.blockIndex?.let { copy(block = it, commentId = id) }
        else -> null
    }
}

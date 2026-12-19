package com.novelrealm.module.discussion.message;

import org.jspecify.annotations.Nullable;

/**
 * A message of a discussion as the events carry it to the notifications: one just posted, which its mentions are
 * attached to and which the reply and mention events carry, or one a reader reacted to, which a reaction event carries.
 *
 * @param blockIndex the passage as the reader displayed it when posting; null for a message under a chapter
 */
public record MessagePostedEvent(
        SourceKind kind,
        Long messageId,
        Long authorId,
        Long chapterId,
        @Nullable Integer blockIndex,
        String body
) {
    public static MessagePostedEvent chapter(CommentProjection comment) {
        return new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, comment.getId(), comment.getUserId(),
                comment.getChapterId(), null, comment.getBody());
    }

    public static MessagePostedEvent passage(CommentProjection comment, int blockIndex) {
        return new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, comment.getId(), comment.getUserId(),
                comment.getChapterId(), blockIndex, comment.getBody());
    }
}

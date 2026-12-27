package com.novelrealm.module.discussion.message;

import org.jspecify.annotations.Nullable;

/** A discussion message and its location. Only a passage needs a block index. */
public record MessagePostedEvent(
        SourceKind kind,
        Long messageId,
        Long authorId,
        Long locationId,
        @Nullable Integer blockIndex,
        String body
) {
    public record Edited(MessagePostedEvent message) {}

    public static MessagePostedEvent post(long id, long author, long post, String body) {
        return new MessagePostedEvent(SourceKind.POST_COMMENT, id, author, post, null, body);
    }

    public static MessagePostedEvent chapter(CommentProjection.InChapter comment) {
        return new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, comment.getId(), comment.getUserId(),
                comment.getChapterId(), null, comment.getBody());
    }

    public static MessagePostedEvent passage(CommentProjection.InChapter comment, int blockIndex) {
        return new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, comment.getId(), comment.getUserId(),
                comment.getChapterId(), blockIndex, comment.getBody());
    }
}

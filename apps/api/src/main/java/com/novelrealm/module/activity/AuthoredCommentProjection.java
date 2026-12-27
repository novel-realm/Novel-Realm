package com.novelrealm.module.activity;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.authored.AuthoredChapterCommentProjection;
import com.novelrealm.module.passage.authored.AuthoredPassageCommentProjection;

/**
 * A message of the feed before it is placed in its novel and chapter, whichever table it comes from. A passage comment
 * carries its anchor as stored, and the start of its block when it was kept; a message under a chapter has neither.
 */
record AuthoredCommentProjection(
        MyCommentResponse.Kind kind,
        Long id,
        String body,
        @Nullable String gifUrl,
        @Nullable String gifPreviewUrl,
        boolean spoiler,
        boolean reply,
        Long chapterId,
        @Nullable Integer storedBlockIndex,
        @Nullable String storedTextHash,
        @Nullable String storedPrevHash,
        @Nullable String storedNextHash,
        @Nullable String storedExcerpt,
        Instant createdAt
) {
    static AuthoredCommentProjection of(AuthoredChapterCommentProjection comment) {
        return new AuthoredCommentProjection(
                MyCommentResponse.Kind.CHAPTER,
                comment.id(),
                comment.body(),
                comment.gifUrl(),
                comment.gifPreviewUrl(),
                comment.spoiler(),
                comment.reply(),
                comment.chapterId(),
                null,
                null,
                null,
                null,
                null,
                comment.createdAt());
    }

    static AuthoredCommentProjection of(AuthoredPassageCommentProjection comment) {
        return new AuthoredCommentProjection(
                MyCommentResponse.Kind.PASSAGE,
                comment.id(),
                comment.body(),
                comment.gifUrl(),
                comment.gifPreviewUrl(),
                comment.spoiler(),
                comment.reply(),
                comment.chapterId(),
                comment.blockIndex(),
                comment.textHash(),
                comment.prevHash(),
                comment.nextHash(),
                comment.excerpt(),
                comment.createdAt());
    }
}

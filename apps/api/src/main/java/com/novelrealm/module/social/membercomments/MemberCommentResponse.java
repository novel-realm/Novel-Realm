package com.novelrealm.module.social.membercomments;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.SourceKind;

/**
 * A comment a member wrote under a chapter or on a passage, placed in its novel and chapter for their profile. Past the
 * progress of the viewer it is gated: {@code spoilerHidden} is true and the text, the passage, the GIF and the mentions
 * are absent, while the novel and the number of the chapter stay, so the viewer knows what to read before revealing it;
 * the title of the chapter, which may give away what happens there, is empty until then. {@code spoiler} says its author
 * or the one who opened its thread marked it as a spoiler, which the clients still veil with one tap once it is open.
 * A passage comment quotes the start of its block as kept when it was written, and {@code blockIndex} is the index of
 * the block then, a hint the app resolves with {@code textHash}, {@code prevHash} and {@code nextHash}; one written
 * before its excerpt was kept quotes nothing. {@code novelRef} locates
 * the edition of the chapter at its source and {@code chapterRef} the chapter, null for a chapter without an address
 * there.
 */
public record MemberCommentResponse(
        long id,
        MemberCommentKind kind,
        long novelId,
        String novelTitle,
        @Nullable String novelCoverUrl,
        long chapterId,
        int chapterNumber,
        String chapterTitle,
        @Nullable Integer blockIndex,
        @Nullable String passageExcerpt,
        @Nullable String body,
        @Nullable String gifUrl,
        @Nullable String gifPreviewUrl,
        List<MentionResponse> mentions,
        boolean reply,
        boolean edited,
        long likes,
        long replyCount,
        Instant createdAt,
        boolean spoilerHidden,
        boolean spoiler,
        @Nullable String textHash,
        @Nullable String prevHash,
        @Nullable String nextHash,
        @Nullable NovelRefResponse novelRef,
        @Nullable ChapterRefResponse chapterRef
) {

    public enum MemberCommentKind {
        CHAPTER, PASSAGE;

        SourceKind source() {
            return this == CHAPTER ? SourceKind.CHAPTER_COMMENT : SourceKind.PASSAGE_COMMENT;
        }
    }
}

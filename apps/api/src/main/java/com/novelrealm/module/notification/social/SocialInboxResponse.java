package com.novelrealm.module.notification.social;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;

public record SocialInboxResponse(List<SocialNoticeResponse> items, @Nullable String nextCursor, long unreadCount) {

    /**
     * Keep kind open-ended so older clients can skip unfamiliar notices. {@code novelRef} locates the edition of the
     * chapter, or the work's default one, at its source, and {@code chapterRef} the chapter, null for a chapter without
     * an address there and untitled until the recipient has read it. {@code excerpt} is the beginning of the comment, or
     * of the reply under a post, {@code replyId}; {@code messageId} is the direct message a reaction was put on.
     */
    public record SocialNoticeResponse(String id, long seq, String kind, boolean read, Instant createdAt,
            @Nullable Long actorId, @Nullable String actorPseudo, @Nullable String actorAvatarUrl,
            @Nullable Long novelId, @Nullable String novelTitle, @Nullable Long chapterId, @Nullable Integer chapterNumber,
            @Nullable String commentKind, @Nullable Long commentId, @Nullable Integer blockIndex,
            @Nullable String excerpt, int eventCount, @Nullable NovelRefResponse novelRef,
            @Nullable ChapterRefResponse chapterRef,
            @Schema(defaultValue = "false") boolean actorDeleted, @Nullable Long postId,
            @Nullable Long conversationId, @Nullable Long replyId, @Nullable Long messageId) {

        SocialNoticeResponse located(LocatorProjection locators, boolean chapterOpen) {
            ChapterRefResponse chapter = locators.chapter(chapterId);

            return new SocialNoticeResponse(id, seq, kind, read, createdAt, actorId, actorPseudo, actorAvatarUrl, novelId,
                    novelTitle, chapterId, chapterNumber, commentKind, commentId, blockIndex, excerpt, eventCount,
                    locators.novel(novelId, chapterId),
                    chapterOpen || chapter == null ? chapter : chapter.untitled(), actorDeleted, postId,
                    conversationId, replyId, messageId);
        }
    }
}

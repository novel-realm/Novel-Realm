package com.novelrealm.module.notification.social;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;

public record SocialInboxResponse(List<SocialNoticeResponse> items, @Nullable String nextCursor, long unreadCount) {

    /** A review has a reviewId and a novel locator until the author shares it in a post. */
    public record SocialNoticeResponse(String id, long seq, String kind, boolean read, Instant createdAt,
            @Nullable Long actorId, @Nullable String actorPseudo, @Nullable String actorAvatarUrl,
            @Nullable Long novelId, @Nullable String novelTitle, @Nullable Long chapterId, @Nullable Integer chapterNumber,
            @Nullable String commentKind, @Nullable Long commentId, @Nullable Integer blockIndex,
            @Nullable String excerpt, int eventCount, @Nullable NovelRefResponse novelRef,
            @Nullable ChapterRefResponse chapterRef,
            @Schema(defaultValue = "false") boolean actorDeleted, @Nullable Long postId,
            @Nullable Long conversationId, @Nullable Long replyId, @Nullable Long messageId,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Long reviewId) {

        SocialNoticeResponse located(LocatorProjection locators) {
            return new SocialNoticeResponse(id, seq, kind, read, createdAt, actorId, actorPseudo, actorAvatarUrl, novelId,
                    novelTitle, chapterId, chapterNumber, commentKind, commentId, blockIndex, excerpt, eventCount,
                    locators.novel(novelId, chapterId), locators.chapter(chapterId, excerpt != null), actorDeleted,
                    postId, conversationId, replyId, messageId, reviewId);
        }
    }
}

package com.novelrealm.module.notification.bell;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.discussion.message.SourceKind;

/**
 * A line of the bell, with what it shows and where it leads. A former actor has no profile link. {@code novelRef} locates
 * the edition of the chapter, or the work's default one, at its source, and {@code chapterRef} the chapter, null too
 * for a chapter without an address there.
 *
 * @param seq the place of the notification in the bell of its user; {@code after} on the list reads from it
 * @param commentKind whether the discussion is under the chapter or on a passage
 * @param blockIndex the passage as displayed when the event happened; null under a chapter
 * @param excerpt the beginning of the current message when its spoiler gate allows it
 * @param eventCount the people behind the line: those whose emoji or vote for it announces, the ones who left or whom
 *                   the user hides aside, else 1
 */
public record NotificationResponse(
        Long id,
        Long seq,
        NotificationType type,
        @Nullable Long actorId,
        @Nullable String actorPseudo,
        @Nullable String actorAvatarUrl,
        @Nullable Long novelId,
        @Nullable String novelTitle,
        @Nullable String novelCoverUrl,
        @Nullable Long chapterId,
        @Nullable Integer chapterNumber,
        @Nullable String chapterTitle,
        @Schema(implementation = SourceKind.Chapter.class) @Nullable SourceKind commentKind,
        @Nullable Long commentId,
        @Nullable Integer blockIndex,
        @Nullable String excerpt,
        int eventCount,
        boolean read,
        Instant createdAt,
        @Nullable NovelRefResponse novelRef,
        @Nullable ChapterRefResponse chapterRef,
        @Schema(defaultValue = "false") boolean actorDeleted
) {}

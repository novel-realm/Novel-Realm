package com.novelrealm.module.discussion.authored;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/** A comment a reader wrote under a chapter, still visible. */
public record AuthoredChapterCommentProjection(
        Long id,
        String body,
        @Nullable String gifUrl,
        @Nullable String gifPreviewUrl,
        boolean spoiler,
        boolean reply,
        Long chapterId,
        Instant createdAt
) {}

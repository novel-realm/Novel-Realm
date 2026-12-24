package com.novelrealm.module.insight.novel;

import java.time.Instant;

/** What a chapter drew in a period. {@code spoilers} counts the comments marked as such, {@code members} who took part. */
record ChapterInsightResponse(long novelId, String novelTitle, long chapterId, long chapter, long passageComments,
        long chapterComments, long reactions, long quotes, long spoilers, long members, Instant lastAt) {}

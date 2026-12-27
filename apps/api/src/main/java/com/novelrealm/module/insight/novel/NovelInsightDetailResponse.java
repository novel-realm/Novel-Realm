package com.novelrealm.module.insight.novel;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.MetricResponse;

/**
 * A novel and its readers. The members, the steps and the sheets cover its whole life, the figures and the commented
 * chapters the period.
 *
 * @param chapters      the chapters of its longest edition
 * @param rating        the mean of its ratings, null without one
 * @param openedMembers the members who opened it at least once
 * @param readers       its readers but the ones whose profile is private, most reading time first
 * @param sheets        its editions, and those of the works that have the same title
 */
record NovelInsightDetailResponse(InsightPeriodResponse period, long novelId, String title, String author, long chapters,
        @Nullable Double rating, long openedMembers, long libraryMembers, List<MetricResponse> metrics,
        List<ReadingStepResponse> steps, List<ChapterInsightResponse> commentedChapters,
        List<NovelReaderResponse> readers, List<NovelReviewResponse> reviews, List<NovelSheetResponse> sheets) {

    /**
     * The members whose furthest chapter falls in a range. {@code stillReading} opened the novel in the last 14 days,
     * {@code stopped} did not.
     */
    record ReadingStepResponse(long fromChapter, long toChapter, long members, long stillReading, long stopped) {}

    /** {@code chapter} is the furthest one reached, 0 while none is known, {@code kept} whether it is in their library. */
    record NovelReaderResponse(long memberId, String pseudo, String source, long chapter, long readingTimeMs,
            long readingDays, long comments, boolean kept, @Nullable Instant lastReadAt) {}

    /** {@code chapter} is the furthest one the reviewer has reached, null when they read none here or keep it private. */
    record NovelReviewResponse(long reviewId, long memberId, String pseudo, int rating, @Nullable String body,
            @Nullable Long chapter, Instant writtenAt, @Schema(defaultValue = "false") boolean spoiler) {}

    /**
     * {@code current} tells the sheets of this work from those of the works that double it. {@code reviews} are those of
     * the whole work, since a review names no edition.
     */
    record NovelSheetResponse(long novelId, String source, String language, long readers, long comments, long reviews,
            boolean current) {}
}

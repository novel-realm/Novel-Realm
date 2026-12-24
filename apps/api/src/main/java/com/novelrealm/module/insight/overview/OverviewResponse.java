package com.novelrealm.module.insight.overview;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.insight.scope.FirstStepsResponse;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.MetricResponse;

/**
 * The first page of the admin space.
 *
 * @param newestMembers the last ones to join in the period, newest first
 * @param languages     the members seen in the period by the language of their account, most members first
 */
record OverviewResponse(InsightPeriodResponse period, List<MetricResponse> metrics, OverviewTodoResponse todo,
        FirstStepsResponse firstSteps, List<NewMemberResponse> newestMembers, List<LanguageInsightResponse> languages) {

    /** What waits for the team. {@code unopenedMembers} joined in the period and opened no chapter. */
    record OverviewTodoResponse(long reports, long duplicatedNovels, long unopenedMembers) {}

    record NewMemberResponse(long id, String pseudo, Instant joinedAt, @Nullable String firstNovelTitle,
            @Nullable String firstSource, long finishedChapters, long readingTimeMs) {}

    /** {@code language} is null for the members whose app never said it. */
    record LanguageInsightResponse(@Nullable String language, long activeMembers, long newMembers, long readers,
            long readingTimeMs, long finishedChapters, long messages) {}
}

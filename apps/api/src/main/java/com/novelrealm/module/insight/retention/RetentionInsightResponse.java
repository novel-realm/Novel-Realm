package com.novelrealm.module.insight.retention;

import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.insight.scope.FirstStepsResponse;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;

/**
 * How long members stay. One is still there after some days when they were seen that long after joining, or later.
 *
 * @param marks      1, 7 and 30 days after joining, for everyone
 * @param unopened   the members who joined in the period and opened no chapter
 * @param curve      the share still there after 0, 1, 2... days, as far as 5 members allow, 60 days at most
 * @param weeks      the 12 last weeks with a new member, newest first
 */
record RetentionInsightResponse(InsightPeriodResponse period, List<RetentionMarkResponse> marks, long unopened,
        List<Double> curve, FirstStepsResponse firstSteps, List<RetentionWeekResponse> weeks,
        List<RetentionGroupResponse> firstNovels, List<RetentionGroupResponse> firstSources,
        List<RetentionGroupResponse> languages) {

    /**
     * The share of members still there {@code day} days after joining, among the {@code members} who joined that long
     * ago. {@code share} is null while none did.
     */
    record RetentionMarkResponse(int day, @Nullable Double share, long members) {}

    /** The members who joined in a week that starts on a Monday, 1, 2, 3, 5, 7, 14, 21 and 30 days after. */
    record RetentionWeekResponse(LocalDate weekStart, long members, List<RetentionMarkResponse> marks) {}

    /**
     * The members who started the same way, 1, 7 and 30 days after joining.
     *
     * @param label         the title of a novel, the key of a source or the tag of a language, null when unknown
     * @param finishedShare those who finished a chapter
     * @param keptShare     those who keep a novel in their library
     */
    record RetentionGroupResponse(@Nullable String label, long members, double finishedShare, double keptShare,
            List<RetentionMarkResponse> marks) {}
}

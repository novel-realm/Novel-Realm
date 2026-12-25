package com.novelrealm.module.insight.member;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.MetricResponse;

/**
 * A member in detail.
 *
 * @param sources              where they read, since they joined
 * @param notificationsEnabled whether their last phone rings, null when they registered none
 * @param passwordAccount      whether they sign in with a password, which the team can then reset, rather than with Google
 * @param suspension           the one in force, null without one
 * @param writtenMessages      everything they wrote for others, whatever the period
 */
record MemberInsightDetailResponse(InsightPeriodResponse period, MemberInsightResponse member, @Nullable String language,
        List<String> sources, @Nullable Boolean notificationsEnabled, boolean team, boolean passwordAccount,
        @Nullable SuspensionResponse suspension, long writtenMessages, List<MetricResponse> metrics,
        List<MemberNovelInsightResponse> novels) {

    /**
     * A novel of a member, since they joined.
     *
     * @param title    null when their profile is private
     * @param chapter  the furthest one reached
     * @param chapters those the catalogue holds of its edition, 0 when it holds none
     * @param lastReadAt null for a novel they imported and never opened here
     */
    record MemberNovelInsightResponse(@Nullable Long novelId, @Nullable String title, String source, boolean kept,
            long chapter, long chapters, long readingDays, long readingTimeMs, @Nullable Instant lastReadAt) {}
}

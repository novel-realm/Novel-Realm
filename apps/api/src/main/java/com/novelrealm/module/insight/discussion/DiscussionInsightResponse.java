package com.novelrealm.module.insight.discussion;

import java.time.Instant;
import java.util.List;

import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.MetricResponse;

/** What was written in a period, by novel and by member, most messages first. */
record DiscussionInsightResponse(InsightPeriodResponse period, List<MetricResponse> metrics,
        List<DiscussedNovelResponse> novels, List<WritingMemberResponse> members) {

    /** {@code comments} adds up those on passages, those under chapters and the reviews. */
    record DiscussedNovelResponse(long novelId, String title, long comments, long members, long passageComments,
            long chapterComments, long reviews) {}

    /** {@code feedMessages} counts the posts and the replies of the feed. */
    record WritingMemberResponse(long memberId, String pseudo, long messages, long passageComments, long chapterComments,
            long reviews, long feedMessages, Instant lastAt) {}
}

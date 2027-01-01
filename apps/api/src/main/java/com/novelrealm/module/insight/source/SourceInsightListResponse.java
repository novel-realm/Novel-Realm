package com.novelrealm.module.insight.source;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.MetricResponse;

/**
 * Every source the index of the extensions lists, and every source of a repository a member keeps, read or reported,
 * most readers first, those nobody read in the period last.
 */
record SourceInsightListResponse(InsightPeriodResponse period, long readers, List<SourceInsightResponse> sources) {

    /**
     * A source in a period.
     *
     * @param source          its family key in the index, or its fixed name, such as {@code lnreader:royalroad}
     * @param languages       the languages it publishes in, BCP 47 tags, or {@code all}
     * @param readers         its readers, day by day
     * @param libraryNovels   the novels members keep from it today, one per member
     * @param catalogueNovels the works of the catalogue it publishes
     * @param addedLastWeek   those it added over the last 7 days, whatever the period
     */
    record SourceInsightResponse(String source, List<String> languages, MetricResponse readers, long readingTimeMs,
            long finishedChapters, long novelsRead, long libraryNovels, long catalogueNovels, long addedLastWeek,
            @Nullable Instant lastAddedAt) {}
}

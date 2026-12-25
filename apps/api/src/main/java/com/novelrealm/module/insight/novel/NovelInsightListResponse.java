package com.novelrealm.module.insight.novel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.insight.scope.InsightPeriodResponse;

/**
 * The novels read in a period, most readers first.
 *
 * @param readers every reader of the period, against which the share of a novel is told
 */
record NovelInsightListResponse(InsightPeriodResponse period, long readers, List<NovelInsightResponse> novels) {

    /**
     * A novel read in the period, in the sources the page covers. What members wrote is told whatever the source.
     *
     * @param novelId        null for a novel the catalogue does not hold yet, which has no page
     * @param sources        where its readers of the period read it
     * @param previousReaders null when the server did not keep the reading of the period before
     * @param libraryMembers the members who keep it in their library today
     * @param duplicated     whether another work of the catalogue has the same title
     */
    record NovelInsightResponse(@Nullable Long novelId, String title, @Nullable String author, List<String> sources,
            long readers, @Nullable Long previousReaders, long readingTimeMs, long finishedChapters, long comments,
            long reactions, long libraryMembers, boolean duplicated) {}
}

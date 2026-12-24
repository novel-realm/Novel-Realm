package com.novelrealm.module.insight.novel;

import java.util.List;

import com.novelrealm.module.insight.scope.InsightPeriodResponse;

/** The chapters members talked about in a period, most comments first. */
record ChapterInsightListResponse(InsightPeriodResponse period, List<ChapterInsightResponse> chapters) {}

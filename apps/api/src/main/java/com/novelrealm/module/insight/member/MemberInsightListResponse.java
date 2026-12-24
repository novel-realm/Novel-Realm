package com.novelrealm.module.insight.member;

import java.util.List;

import com.novelrealm.module.insight.scope.InsightPeriodResponse;

/** The members of a group, last seen first. With a source, those who read from it in the period. */
record MemberInsightListResponse(InsightPeriodResponse period, List<MemberInsightResponse> members) {}

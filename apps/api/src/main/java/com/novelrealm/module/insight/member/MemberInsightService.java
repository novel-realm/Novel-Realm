package com.novelrealm.module.insight.member;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.insight.member.MemberInsightDetailResponse.MemberNovelInsightResponse;
import com.novelrealm.module.insight.member.MemberInsightRepository.MemberAccountProjection;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricFilterRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** Lists the members and details one of them. */
@Service
@Transactional(readOnly = true)
class MemberInsightService {

    private static final List<MetricKind> METRICS = List.of(MetricKind.READING_TIME, MetricKind.FINISHED_CHAPTERS,
            MetricKind.READING_DAYS, MetricKind.TIME_PER_READING_DAY, MetricKind.MESSAGES);

    private final MemberInsightRepository members;
    private final MetricService metrics;
    private final MemberSuspensionService suspensions;

    MemberInsightService(MemberInsightRepository members, MetricService metrics, MemberSuspensionService suspensions) {
        this.members = members;
        this.metrics = metrics;
        this.suspensions = suspensions;
    }

    MemberInsightListResponse members(InsightScopeRequest scope, @Nullable String source) {
        return new MemberInsightListResponse(scope.period(), members.members(scope, source));
    }

    /** Counts the member whatever the group of the scope. */
    MemberInsightDetailResponse member(InsightScopeRequest scope, long memberId) {
        var everyone = new InsightScopeRequest(scope.days(), InsightGroupType.ALL);
        MemberInsightResponse member = members.member(everyone.period(), memberId)
                .orElseThrow(() -> new ApiException(Platform.RESOURCE_NOT_FOUND));
        MemberAccountProjection account = members.account(memberId);
        List<MemberNovelInsightResponse> novels = members.novels(memberId);
        List<String> sources = novels.stream().filter(novel -> novel.lastReadAt() != null)
                .map(MemberNovelInsightResponse::source).distinct().toList();

        return new MemberInsightDetailResponse(everyone.period(), member, account.language(), sources,
                account.notificationsEnabled(), account.team(), account.passwordAccount(),
                suspensions.current(memberId).orElse(null), account.writtenMessages(),
                metrics.metrics(everyone, MetricFilterRequest.ofMember(memberId), METRICS), novels);
    }
}

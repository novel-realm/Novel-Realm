package com.novelrealm.module.insight.member;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** The members, and one of them in detail. */
@RestController
@RequestMapping("/api/admin/insight/members")
class MemberInsightController {

    private final AdminAccessService admins;
    private final MemberInsightService memberInsightService;

    MemberInsightController(AdminAccessService admins, MemberInsightService memberInsightService) {
        this.admins = admins;
        this.memberInsightService = memberInsightService;
    }

    @GetMapping
    MemberInsightListResponse members(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, @RequestParam(required = false) @Nullable String source,
            Authentication authentication) {
        admins.require(authentication);

        return memberInsightService.members(new InsightScopeRequest(days, group), source);
    }

    @GetMapping("/{id}")
    MemberInsightDetailResponse member(@PathVariable long id,
            @RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days, Authentication authentication) {
        admins.require(authentication);

        return memberInsightService.member(new InsightScopeRequest(days, InsightGroupType.ALL), id);
    }
}

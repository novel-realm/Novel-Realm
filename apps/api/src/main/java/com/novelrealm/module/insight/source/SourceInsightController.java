package com.novelrealm.module.insight.source;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** The sources members read from. */
@RestController
@RequestMapping("/api/admin/insight/sources")
class SourceInsightController {

    private final AdminAccessService admins;
    private final SourceInsightService sourceInsightService;

    SourceInsightController(AdminAccessService admins, SourceInsightService sourceInsightService) {
        this.admins = admins;
        this.sourceInsightService = sourceInsightService;
    }

    @GetMapping
    SourceInsightListResponse sources(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, Authentication authentication) {
        admins.require(authentication);

        return sourceInsightService.sources(new InsightScopeRequest(days, group));
    }
}

package com.novelrealm.module.insight.overview;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** The first page of the admin space. */
@RestController
@RequestMapping("/api/admin/insight/overview")
class OverviewController {

    private final AdminAccessService admins;
    private final OverviewService overviewService;

    OverviewController(AdminAccessService admins, OverviewService overviewService) {
        this.admins = admins;
        this.overviewService = overviewService;
    }

    @GetMapping
    OverviewResponse overview(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, Authentication authentication) {
        admins.require(authentication);

        return overviewService.overview(new InsightScopeRequest(days, group));
    }
}

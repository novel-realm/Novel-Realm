package com.novelrealm.module.insight.retention;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** Who stays after joining. */
@RestController
@RequestMapping("/api/admin/insight/retention")
class RetentionInsightController {

    private final AdminAccessService admins;
    private final RetentionInsightService retentionInsightService;

    RetentionInsightController(AdminAccessService admins, RetentionInsightService retentionInsightService) {
        this.admins = admins;
        this.retentionInsightService = retentionInsightService;
    }

    @GetMapping
    RetentionInsightResponse retention(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, Authentication authentication) {
        admins.require(authentication);

        return retentionInsightService.retention(new InsightScopeRequest(days, group));
    }
}

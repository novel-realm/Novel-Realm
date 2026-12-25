package com.novelrealm.module.insight.appversion;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;

/** The versions of the app members run. */
@RestController
@RequestMapping("/api/admin/insight/application")
class ApplicationInsightController {

    private final AdminAccessService admins;
    private final ApplicationInsightService applicationInsightService;

    ApplicationInsightController(AdminAccessService admins, ApplicationInsightService applicationInsightService) {
        this.admins = admins;
        this.applicationInsightService = applicationInsightService;
    }

    @GetMapping
    ApplicationInsightResponse application(@RequestParam(defaultValue = "ALL") InsightGroupType group, Authentication authentication) {
        admins.require(authentication);

        return applicationInsightService.application(group);
    }
}

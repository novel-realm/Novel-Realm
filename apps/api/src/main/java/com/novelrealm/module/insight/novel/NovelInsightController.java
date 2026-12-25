package com.novelrealm.module.insight.novel;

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

/** The novels members read, and one of them in detail. */
@RestController
@RequestMapping("/api/admin/insight/novels")
class NovelInsightController {

    private final AdminAccessService admins;
    private final NovelInsightService novelInsightService;

    NovelInsightController(AdminAccessService admins, NovelInsightService novelInsightService) {
        this.admins = admins;
        this.novelInsightService = novelInsightService;
    }

    @GetMapping
    NovelInsightListResponse novels(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, @RequestParam(required = false) @Nullable String source,
            Authentication authentication) {
        admins.require(authentication);

        return novelInsightService.novels(new InsightScopeRequest(days, group), source);
    }

    @GetMapping("/{id}")
    NovelInsightDetailResponse novel(@PathVariable long id, @RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, Authentication authentication) {
        admins.require(authentication);

        return novelInsightService.novel(new InsightScopeRequest(days, group), id);
    }
}

package com.novelrealm.module.insight.search;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;

/** The search of the admin space. */
@RestController
@RequestMapping("/api/admin/insight/search")
class InsightSearchController {

    private final AdminAccessService admins;
    private final InsightSearchService insightSearchService;

    InsightSearchController(AdminAccessService admins, InsightSearchService insightSearchService) {
        this.admins = admins;
        this.insightSearchService = insightSearchService;
    }

    @GetMapping
    InsightSearchResponse search(@RequestParam String q, Authentication authentication) {
        admins.require(authentication);

        return insightSearchService.search(q);
    }
}

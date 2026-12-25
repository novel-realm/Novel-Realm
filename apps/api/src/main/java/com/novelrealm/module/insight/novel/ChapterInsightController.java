package com.novelrealm.module.insight.novel;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** The chapters members talk about. */
@RestController
@RequestMapping("/api/admin/insight/chapters")
class ChapterInsightController {

    private final AdminAccessService admins;
    private final ChapterInsightService chapterInsightService;

    ChapterInsightController(AdminAccessService admins, ChapterInsightService chapterInsightService) {
        this.admins = admins;
        this.chapterInsightService = chapterInsightService;
    }

    @GetMapping
    ChapterInsightListResponse chapters(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, Authentication authentication) {
        admins.require(authentication);
        var scope = new InsightScopeRequest(days, group);

        return new ChapterInsightListResponse(scope.period(), chapterInsightService.chapters(scope, null));
    }
}

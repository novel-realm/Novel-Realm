package com.novelrealm.module.insight.discussion;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** What members write, by novel and by member. */
@RestController
@RequestMapping("/api/admin/insight/discussions")
class DiscussionInsightController {

    private final AdminAccessService admins;
    private final DiscussionInsightService discussionInsightService;

    DiscussionInsightController(AdminAccessService admins, DiscussionInsightService discussionInsightService) {
        this.admins = admins;
        this.discussionInsightService = discussionInsightService;
    }

    @GetMapping
    DiscussionInsightResponse discussions(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, Authentication authentication) {
        admins.require(authentication);

        return discussionInsightService.discussions(new InsightScopeRequest(days, group));
    }
}

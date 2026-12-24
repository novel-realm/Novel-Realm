package com.novelrealm.module.insight.discussion;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** The messages members wrote, newest first. */
@RestController
@RequestMapping("/api/admin/insight/messages")
class WrittenMessageController {

    private final AdminAccessService admins;
    private final WrittenMessageService writtenMessageService;

    WrittenMessageController(AdminAccessService admins, WrittenMessageService writtenMessageService) {
        this.admins = admins;
        this.writtenMessageService = writtenMessageService;
    }

    /** Those of the period, or with {@code memberId} everything this member wrote, whatever the period and the group. */
    @GetMapping
    WrittenMessagePageResponse messages(@RequestParam(defaultValue = InsightScopeRequest.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "ALL") InsightGroupType group, @RequestParam(required = false) @Nullable Long memberId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "15") int size, Authentication authentication) {
        admins.require(authentication);

        return writtenMessageService.messages(new InsightScopeRequest(days, group), memberId, page, size);
    }
}

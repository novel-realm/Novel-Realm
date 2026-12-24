package com.novelrealm.module.moderation.decision;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.moderation.action.ModerationActionResponse;

/** What a moderator decides about a message. */
@RestController
@RequestMapping("/api/admin/moderation")
class CaseDecisionController {

    private final AdminAccessService admins;
    private final CaseDecisionService caseDecisionService;

    CaseDecisionController(AdminAccessService admins, CaseDecisionService caseDecisionService) {
        this.admins = admins;
        this.caseDecisionService = caseDecisionService;
    }

    @PostMapping("/cases/{id}/decision")
    ModerationActionResponse decide(@PathVariable long id, @Valid @RequestBody ModerationDecisionRequest request,
            Authentication authentication) {
        admins.require(authentication);

        return caseDecisionService.decide(authentication.getName(), id, request);
    }

    /** Hides a message nobody reported. */
    @PostMapping("/messages/{kind}/{id}/hide")
    ModerationActionResponse hide(@PathVariable Target kind, @PathVariable long id, Authentication authentication) {
        admins.require(authentication);

        return caseDecisionService.hide(authentication.getName(), kind, id);
    }
}

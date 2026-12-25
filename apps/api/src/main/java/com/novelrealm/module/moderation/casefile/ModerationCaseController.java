package com.novelrealm.module.moderation.casefile;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.platform.web.CursorPageResponse;

/** The cases that wait for a moderator, oldest first. */
@RestController
@RequestMapping("/api/admin/moderation/cases")
class ModerationCaseController {

    private final AdminAccessService admins;
    private final ModerationCaseService moderationCaseService;

    ModerationCaseController(AdminAccessService admins, ModerationCaseService moderationCaseService) {
        this.admins = admins;
        this.moderationCaseService = moderationCaseService;
    }

    @GetMapping
    CursorPageResponse<ModerationCaseResponse> cases(@RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "50") int limit, Authentication authentication) {
        admins.require(authentication);

        return moderationCaseService.openCases(cursor, limit);
    }

    @GetMapping("/{id}")
    ModerationCaseDetailResponse openCase(@PathVariable long id, Authentication authentication) {
        admins.require(authentication);

        return moderationCaseService.openCase(id);
    }
}

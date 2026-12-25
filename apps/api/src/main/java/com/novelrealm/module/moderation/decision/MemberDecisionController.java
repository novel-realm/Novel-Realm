package com.novelrealm.module.moderation.decision;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.moderation.action.ModerationActionResponse;

/** What the team does to the account of a member. */
@RestController
@RequestMapping("/api/admin/moderation/members/{id}")
class MemberDecisionController {

    private final AdminAccessService admins;
    private final MemberDecisionService memberDecisionService;

    MemberDecisionController(AdminAccessService admins, MemberDecisionService memberDecisionService) {
        this.admins = admins;
        this.memberDecisionService = memberDecisionService;
    }

    @PutMapping("/pseudo")
    ModerationActionResponse rename(@PathVariable long id, @Valid @RequestBody RenameMemberRequest request,
            Authentication authentication) {
        admins.require(authentication);

        return memberDecisionService.rename(authentication.getName(), id, request.pseudo());
    }

    @PostMapping("/temporary-password")
    TemporaryPasswordResponse resetPassword(@PathVariable long id, Authentication authentication) {
        admins.require(authentication);

        return memberDecisionService.resetPassword(authentication.getName(), id);
    }

    @PutMapping("/suspension")
    ModerationActionResponse suspend(@PathVariable long id, @Valid @RequestBody SuspendMemberRequest request,
            Authentication authentication) {
        admins.require(authentication);

        return memberDecisionService.suspend(authentication.getName(), id, request);
    }

    @DeleteMapping("/suspension")
    ModerationActionResponse lift(@PathVariable long id, Authentication authentication) {
        admins.require(authentication);

        return memberDecisionService.lift(authentication.getName(), id);
    }

    @PutMapping("/team")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setTeam(@PathVariable long id, @Valid @RequestBody TeamMembershipRequest request, Authentication authentication) {
        admins.require(authentication);
        memberDecisionService.setTeam(id, request.team());
    }
}

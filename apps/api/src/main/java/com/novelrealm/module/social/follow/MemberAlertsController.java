package com.novelrealm.module.social.follow;

import jakarta.validation.Valid;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MemberAlertsController {

    private final MemberFollowService follows;

    MemberAlertsController(MemberFollowService follows) {
        this.follows = follows;
    }

    @PatchMapping("/api/me/following/{memberId}")
    MemberFollowResponse update(@PathVariable long memberId, @Valid @RequestBody MemberAlertsRequest request, Authentication auth) {
        return follows.updateAlerts(auth.getName(), memberId, request.alerts());
    }
}

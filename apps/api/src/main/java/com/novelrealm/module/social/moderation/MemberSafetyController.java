package com.novelrealm.module.social.moderation;

import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest;
import com.novelrealm.module.social.member.MemberSummaryResponse;
import com.novelrealm.platform.web.CursorPageResponse;

@RestController
@RequestMapping("/api")
class MemberSafetyController {

    private final MemberSafetyService safety;
    private final AdminAccessService admins;

    MemberSafetyController(MemberSafetyService safety, AdminAccessService admins) {
        this.safety = safety;
        this.admins = admins;
    }

    /** The members the viewer blocked, the latest block first. */
    @GetMapping("/me/blocks")
    CursorPageResponse<MemberSummaryResponse> blocks(@RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return safety.restricted(auth.getName(), MemberSafetyService.RestrictionKind.BLOCK, cursor, limit);
    }

    @GetMapping("/me/mutes")
    CursorPageResponse<MemberSummaryResponse> mutes(@RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return safety.restricted(auth.getName(), MemberSafetyService.RestrictionKind.MUTE, cursor, limit);
    }

    @PutMapping("/me/blocks/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(@PathVariable long memberId, Authentication auth) {
        safety.restrict(auth.getName(), memberId, MemberSafetyService.RestrictionKind.BLOCK, true);
    }

    @DeleteMapping("/me/blocks/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@PathVariable long memberId, Authentication auth) {
        safety.restrict(auth.getName(), memberId, MemberSafetyService.RestrictionKind.BLOCK, false);
    }

    @PutMapping("/me/mutes/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void mute(@PathVariable long memberId, Authentication auth) {
        safety.restrict(auth.getName(), memberId, MemberSafetyService.RestrictionKind.MUTE, true);
    }

    @DeleteMapping("/me/mutes/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unmute(@PathVariable long memberId, Authentication auth) {
        safety.restrict(auth.getName(), memberId, MemberSafetyService.RestrictionKind.MUTE, false);
    }

    @PostMapping("/community/{kind}/{id}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportContribution(@PathVariable Target kind, @PathVariable long id, @Valid @RequestBody SocialReportRequest request,
            Authentication auth) {
        safety.reportContribution(auth.getName(), kind, id, request);
    }

    @PostMapping("/members/{id}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportMember(@PathVariable long id, @Valid @RequestBody SocialReportRequest request, Authentication auth) {
        safety.reportMember(auth.getName(), id, request);
    }

    @PostMapping("/social/posts/{id}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportPost(@PathVariable long id, @Valid @RequestBody SocialReportRequest request, Authentication auth) {
        safety.reportPost(auth.getName(), id, request);
    }

    @PostMapping("/social/posts/{id}/replies/{replyId}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportReply(@PathVariable long id, @PathVariable long replyId, @Valid @RequestBody SocialReportRequest request,
            Authentication auth) {
        safety.reportReply(auth.getName(), id, replyId, request);
    }

    @GetMapping("/admin/social/reports")
    CursorPageResponse<SocialReportResponse> reports(@RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        admins.require(auth);

        return safety.unresolved(cursor, limit);
    }

    @PutMapping("/admin/social/reports/{id}/reviewed")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markReviewed(@PathVariable long id, Authentication auth) {
        admins.require(auth);
        safety.review(id);
    }
}

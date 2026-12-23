package com.novelrealm.module.messaging.moderation;

import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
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
import com.novelrealm.module.account.directory.SocialReportRequest;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.platform.web.CursorPageResponse;

@RestController
@RequestMapping("/api/messaging")
class MessageReportController {

    private final MessagingAccessService access;
    private final MessageReportService reports;
    private final AdminAccessService admins;

    MessageReportController(MessagingAccessService access, MessageReportService reports, AdminAccessService admins) {
        this.access = access;
        this.reports = reports;
        this.admins = admins;
    }

    @PostMapping("/conversations/{id}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportConversation(@PathVariable long id, @Valid @RequestBody SocialReportRequest request, Authentication auth) {
        reports.report(access.viewer(auth.getName()), id, null, request);
    }

    @PostMapping("/conversations/{id}/messages/{messageId}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportMessage(@PathVariable long id, @PathVariable long messageId, @Valid @RequestBody SocialReportRequest request, Authentication auth) {
        reports.report(access.viewer(auth.getName()), id, messageId, request);
    }

    @GetMapping("/reports")
    CursorPageResponse<MessageReportService.DirectReportResponse> reports(@RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        admins.require(auth);

        return reports.unresolved(cursor, limit);
    }

    @PutMapping("/reports/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(@PathVariable long id, Authentication auth) {
        admins.require(auth);
        reports.review(id);
    }
}

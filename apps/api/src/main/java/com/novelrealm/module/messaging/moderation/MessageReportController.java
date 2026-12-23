package com.novelrealm.module.messaging.moderation;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.directory.SocialReportRequest;
import com.novelrealm.module.messaging.access.MessagingAccessService;

@RestController
@RequestMapping("/api/messaging")
class MessageReportController {

    private final MessagingAccessService access;
    private final MessageReportService reports;

    MessageReportController(MessagingAccessService access, MessageReportService reports) {
        this.access = access;
        this.reports = reports;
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
}

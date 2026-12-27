package com.novelrealm.module.notification.social;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Size;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.notification.bell.UnreadCountResponse;

@RestController
@RequestMapping("/api/social/notifications")
class SocialInboxController {

    private final SocialInboxService inbox;
    private final SocialReceiptService receipts;
    private final HttpServletRequest request;

    SocialInboxController(SocialInboxService inbox, SocialReceiptService receipts, HttpServletRequest request) {
        this.inbox = inbox;
        this.receipts = receipts;
        this.request = request;
    }

    @GetMapping
    SocialInboxResponse notifications(@RequestParam(defaultValue = "false") boolean unreadOnly, @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return inbox.list(InboxRequest.from(auth, request), unreadOnly, cursor, limit);
    }

    @GetMapping("/alerts")
    List<SocialInboxResponse.SocialNoticeResponse> alerts(@RequestParam long after,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return inbox.alerts(InboxRequest.from(auth, request), after, limit);
    }

    @GetMapping("/active")
    List<String> activeAlerts(@RequestParam @Size(min = 1, max = 100) List<String> keys, Authentication auth) {
        return inbox.active(InboxRequest.from(auth, request), keys);
    }

    @GetMapping("/{id}")
    SocialInboxResponse.SocialNoticeResponse noticeTarget(@PathVariable String id, Authentication auth) {
        return inbox.target(InboxRequest.from(auth, request), id);
    }

    @GetMapping("/unread-count")
    UnreadCountResponse inboxUnreadCount(Authentication auth) {
        return inbox.unread(InboxRequest.from(auth, request));
    }

    @PutMapping("/{id}/unread")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markUnread(@PathVariable String id, Authentication auth) {
        receipts.read(InboxRequest.from(auth, request), id, false);
    }

    @PutMapping("/targets/{kind}/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readTarget(@PathVariable String kind, @PathVariable long id, Authentication auth) {
        receipts.readTarget(InboxRequest.from(auth, request), kind, id);
    }

    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readGroup(@RequestParam @Size(min = 1, max = 100) List<String> keys, Authentication auth) {
        receipts.readGroup(InboxRequest.from(auth, request), keys);
    }

    @PutMapping("/unread")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unreadGroup(@RequestParam @Size(min = 1, max = 100) List<String> keys, Authentication auth) {
        receipts.unreadGroup(InboxRequest.from(auth, request), keys);
    }

    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markRead(@PathVariable String id, Authentication auth) {
        receipts.read(InboxRequest.from(auth, request), id, true);
    }

    @PutMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markAllRead(Authentication auth) {
        receipts.readAll(InboxRequest.from(auth, request));
    }
}

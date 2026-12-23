package com.novelrealm.module.notification.social;

import java.util.List;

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

    SocialInboxController(SocialInboxService inbox) {
        this.inbox = inbox;
    }

    @GetMapping
    SocialInboxResponse notifications(@RequestParam(defaultValue = "false") boolean unreadOnly, @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return inbox.list(auth.getName(), unreadOnly, cursor, limit);
    }

    @GetMapping("/alerts")
    List<SocialInboxResponse.SocialNoticeResponse> alerts(@RequestParam long after,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return inbox.alerts(auth.getName(), after, limit);
    }

    @GetMapping("/active")
    List<String> activeAlerts(@RequestParam @Size(min = 1, max = 100) List<String> keys, Authentication auth) {
        return inbox.active(auth.getName(), keys);
    }

    @GetMapping("/{id}")
    SocialInboxResponse.SocialNoticeResponse noticeTarget(@PathVariable String id, Authentication auth) {
        return inbox.target(auth.getName(), id);
    }

    @GetMapping("/unread-count")
    UnreadCountResponse inboxUnreadCount(Authentication auth) {
        return inbox.unread(auth.getName());
    }

    @PutMapping("/{id}/unread")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markUnread(@PathVariable String id, Authentication auth) {
        inbox.read(auth.getName(), id, false);
    }

    @PutMapping("/targets/{kind}/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readTarget(@PathVariable String kind, @PathVariable long id, Authentication auth) {
        inbox.readTarget(auth.getName(), kind, id);
    }

    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readGroup(@RequestParam @Size(min = 1, max = 100) List<String> keys, Authentication auth) {
        inbox.readGroup(auth.getName(), keys);
    }

    @PutMapping("/unread")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unreadGroup(@RequestParam @Size(min = 1, max = 100) List<String> keys, Authentication auth) {
        inbox.unreadGroup(auth.getName(), keys);
    }

    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markRead(@PathVariable String id, Authentication auth) {
        inbox.read(auth.getName(), id, true);
    }

    @PutMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markAllRead(Authentication auth) {
        inbox.readAll(auth.getName());
    }
}

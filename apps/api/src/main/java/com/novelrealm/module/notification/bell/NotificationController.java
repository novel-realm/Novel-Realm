package com.novelrealm.module.notification.bell;

import java.util.List;
import jakarta.validation.constraints.Size;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Parameter;

import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.read.NotificationReadResponse;
import com.novelrealm.platform.web.PageResponse;

/**
 * The bell of the signed-in user: no user id in the paths, nobody reads another's bell. The unread count is a route of
 * its own because the app asks for it each time it comes to the foreground: it costs a count, not a page.
 */
@RestController
@RequestMapping("/api/notifications")
class NotificationController {

    private final NotificationService notificationService;

    NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * The bell, the newest first. With {@code after}, the highest seq the client holds, only what came or grew since,
     * the oldest first: the client reads page 0, moves {@code after} to the last seq of the page, and asks again until
     * a page comes back empty.
     */
    @GetMapping
    PageResponse<NotificationResponse> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @Parameter(description = "Read changes after this sequence, oldest first. Start unread catch-up at zero."
                    + " Omit for newest first. With unreadOnly=false, zero still requests the newest page.")
            @RequestParam(required = false) @Nullable Long after,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return PageResponse.from(notificationService.list(authentication.getName(), unreadOnly, after, page, size));
    }

    /** One notification, which a push names by its id. */
    @GetMapping("/{id}")
    NotificationResponse get(@PathVariable Long id, Authentication authentication) {
        return notificationService.get(authentication.getName(), id);
    }

    @GetMapping("/unread-count")
    UnreadCountResponse unreadCount(Authentication authentication) {
        return new UnreadCountResponse(notificationService.unreadCount(authentication.getName()));
    }

    @GetMapping("/unread-ids")
    List<Long> unreadIds(@RequestParam @Size(min = 1, max = 100) List<Long> ids, Authentication authentication) {
        return notificationService.unreadIds(authentication.getName(), ids);
    }

    @PostMapping("/comments/{kind}/{commentId}/read")
    NotificationReadResponse markCommentRead(@PathVariable SourceKind.Chapter kind, @PathVariable Long commentId,
            Authentication authentication) {
        return notificationService.markCommentRead(authentication.getName(), SourceKind.valueOf(kind.name()), commentId);
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markRead(@PathVariable Long id, Authentication authentication) {
        notificationService.markRead(authentication.getName(), id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markAllRead(Authentication authentication) {
        notificationService.markAllRead(authentication.getName());
    }
}

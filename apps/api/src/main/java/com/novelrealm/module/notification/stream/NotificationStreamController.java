package com.novelrealm.module.notification.stream;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

import com.novelrealm.platform.stream.EventStreamService;
import com.novelrealm.platform.stream.InboxClient;

/**
 * The bell of the signed-in user as server-sent events, for the web site, whose tabs cannot receive a push: an event
 * {@code notification} after each notification created or grown and after each mark as read, a comment {@code :ping}
 * every 25 seconds, and the end of the stream after 30 minutes, when the client reconnects.
 */
@RestController
@RequestMapping("/api/notifications")
class NotificationStreamController {

    private final NotificationStreamService streamService;

    NotificationStreamController(NotificationStreamService streamService) {
        this.streamService = streamService;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ApiResponse(
            responseCode = "200",
            description = "Events named notification, whose data is this body",
            content = @Content(
                    mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                    schema = @Schema(implementation = NotificationStreamResponse.class)))
    ResponseEntity<SseEmitter> stream(Authentication authentication, HttpServletRequest request) {
        return EventStreamService.response(streamService.open(authentication.getName(), InboxClient.from(request)));
    }
}

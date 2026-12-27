package com.novelrealm.module.messaging.inbox;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.conversation.ConversationInboxService;
import com.novelrealm.module.messaging.stream.MessagingEvent.MessagingStreamResponse;
import com.novelrealm.module.messaging.stream.MessagingStreamService;
import com.novelrealm.platform.stream.EventStreamService;
import com.novelrealm.platform.stream.InboxClient;

@RestController
@RequestMapping("/api/messaging")
class MessagingStreamController {

    private final MessagingAccessService access;
    private final ConversationInboxService inbox;
    private final MessagingStreamService streams;

    MessagingStreamController(MessagingAccessService access, ConversationInboxService inbox, MessagingStreamService streams) {
        this.access = access;
        this.inbox = inbox;
        this.streams = streams;
    }

    @GetMapping("/unread")
    ConversationInboxService.UnreadResponse unread(Authentication auth) {
        return inbox.unread(access.viewer(auth.getName()));
    }

    @ApiResponse(responseCode = "200", description = "An authenticated SSE stream with events named messaging.",
            content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                    schema = @Schema(implementation = MessagingStreamResponse.class)))
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    ResponseEntity<SseEmitter> stream(
            @Parameter(description = "An id the app draws once per installation; its new stream replaces its previous one.")
            @RequestParam(required = false) @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9-]+") @Nullable String device,
            Authentication auth, HttpServletRequest request) {
        return EventStreamService.response(streams.open(auth.getName(), device, InboxClient.from(request)));
    }
}

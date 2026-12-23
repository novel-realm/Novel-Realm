package com.novelrealm.module.messaging.conversation;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.delivery.DirectAlertResponse;
import com.novelrealm.module.messaging.delivery.MessagingPushService;
import com.novelrealm.platform.web.CursorPageResponse;

@RestController
@RequestMapping("/api/messaging/conversations")
class DirectConversationController {

    private final MessagingAccessService access;
    private final ConversationService conversations;
    private final ConversationInboxService inbox;

    private final MessagingPushService push;

    DirectConversationController(MessagingAccessService access, ConversationService conversations, ConversationInboxService inbox,
            MessagingPushService push) {
        this.access = access;
        this.conversations = conversations;
        this.inbox = inbox;
        this.push = push;
    }

    @GetMapping
    CursorPageResponse<DirectConversationResponse> conversations(
            @Parameter(schema = @Schema(allowableValues = {"inbox", "unread", "requests", "archived"})) @RequestParam(defaultValue = "inbox") String filter,
            @RequestParam(defaultValue = "") String q, @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return inbox.list(access.viewer(auth.getName()), filter, q, cursor, limit);
    }

    @GetMapping("/alerts")
    CursorPageResponse<DirectAlertResponse> alerts(@RequestParam(defaultValue = "0") long after, Authentication auth) {
        return push.unread(access.viewer(auth.getName()), after);
    }

    @PostMapping
    DirectConversationResponse open(@Valid @RequestBody DirectConversationRequest request, Authentication auth) {
        long viewer = access.viewer(auth.getName());

        long conversation = conversations.open(viewer, request.memberId());

        return inbox.one(viewer, conversation);
    }

    @GetMapping("/{id}")
    DirectConversationResponse conversation(@PathVariable long id, Authentication auth) {
        return inbox.one(access.viewer(auth.getName()), id);
    }

    @PatchMapping("/{id}")
    DirectConversationResponse update(@PathVariable long id, @RequestBody DirectConversationRequest.PreferencesRequest body, Authentication auth) {
        long viewer = access.viewer(auth.getName());
        conversations.preferences(viewer, id, body);

        return inbox.one(viewer, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id, Authentication auth) {
        conversations.delete(access.viewer(auth.getName()), id);
    }

    @PutMapping("/{id}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accept(@PathVariable long id, Authentication auth) {
        conversations.decide(access.viewer(auth.getName()), id, true);
    }

    @DeleteMapping("/{id}/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@PathVariable long id, Authentication auth) {
        conversations.decide(access.viewer(auth.getName()), id, false);
    }

    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable long id, @Valid @RequestBody DirectConversationRequest.ReceiptRequest body, Authentication auth) {
        conversations.acknowledge(access.viewer(auth.getName()), id, body.messageId(), true);
    }

    @PutMapping("/{id}/delivered")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delivered(@PathVariable long id, @Valid @RequestBody DirectConversationRequest.ReceiptRequest body, Authentication auth) {
        conversations.acknowledge(access.viewer(auth.getName()), id, body.messageId(), false);
    }

    @PutMapping("/{id}/typing")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void typing(@PathVariable long id, @Valid @RequestBody DirectConversationRequest.TypingRequest body, Authentication auth) {
        conversations.typing(access.viewer(auth.getName()), id, body.typing());
    }
}

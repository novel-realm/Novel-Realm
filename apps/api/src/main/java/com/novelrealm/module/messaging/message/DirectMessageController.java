package com.novelrealm.module.messaging.message;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import com.novelrealm.module.messaging.composition.DirectMessageRequest;
import com.novelrealm.module.messaging.history.DirectMessagePageResponse;
import com.novelrealm.module.messaging.history.DirectMessageQueryService;
import com.novelrealm.module.messaging.history.DirectMessageResponse;
import com.novelrealm.module.messaging.interaction.MessageInteractionService;
import com.novelrealm.module.messaging.sending.DirectMessageService;
import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;

@RestController
@RequestMapping("/api/messaging/conversations/{id}/messages")
class DirectMessageController {

    private final MessagingAccessService access;
    private final DirectMessageService service;
    private final DirectMessageQueryService queries;
    private final MessageInteractionService interactions;

    DirectMessageController(MessagingAccessService access, DirectMessageService service, DirectMessageQueryService queries,
            MessageInteractionService interactions) {
        this.access = access;
        this.service = service;
        this.queries = queries;
        this.interactions = interactions;
    }

    @GetMapping
    DirectMessagePageResponse messages(@PathVariable long id, @RequestParam(required = false) @Nullable Long before,
            @RequestParam(required = false) @Nullable Long after, @RequestParam(defaultValue = "30") int limit, Authentication auth) {
        return queries.page(access.viewer(auth.getName()), id, before, after, limit);
    }

    @GetMapping("/{messageId}")
    DirectMessageResponse message(@PathVariable long id, @PathVariable long messageId,
            @RequestParam(defaultValue = "false") boolean reveal, Authentication auth) {
        return queries.one(access.viewer(auth.getName()), id, messageId, reveal);
    }

    @GetMapping("/{messageId}/anchor")
    QuoteAnchorResponse anchor(@PathVariable long id, @PathVariable long messageId,
            @RequestParam(defaultValue = "false") boolean reveal, Authentication auth) {
        return queries.anchor(auth.getName(), id, messageId, reveal);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DirectMessageResponse send(@PathVariable long id, @Valid @RequestBody DirectMessageRequest body, Authentication auth) {
        return service.send(access.viewer(auth.getName()), id, body);
    }

    @PatchMapping("/{messageId}")
    DirectMessageResponse edit(@PathVariable long id, @PathVariable long messageId,
            @Valid @RequestBody DirectMessageRequest.EditRequest body, Authentication auth) {
        return interactions.edit(auth.getName(), id, messageId, body);
    }

    @DeleteMapping("/{messageId}/everyone")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unsend(@PathVariable long id, @PathVariable long messageId, Authentication auth) {
        interactions.unsend(access.viewer(auth.getName()), id, messageId);
    }

    @DeleteMapping("/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteForMe(@PathVariable long id, @PathVariable long messageId, Authentication auth) {
        interactions.hide(access.viewer(auth.getName()), id, messageId);
    }

    @PutMapping("/{messageId}/reaction")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void react(@PathVariable long id, @PathVariable long messageId, @Valid @RequestBody DirectReactionRequest body, Authentication auth) {
        interactions.reaction(access.viewer(auth.getName()), id, messageId, body.emoji());
    }

    @DeleteMapping("/{messageId}/reaction")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unreact(@PathVariable long id, @PathVariable long messageId, Authentication auth) {
        interactions.reaction(access.viewer(auth.getName()), id, messageId, null);
    }

    record DirectReactionRequest(@NotBlank(message = "{MESSAGE_EMOJI_REQUIRED}") String emoji) {}
}

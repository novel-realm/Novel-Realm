package com.novelrealm.module.messaging.history;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.UserCardProjection;

/**
 * A member a message mentions.
 *
 * @param pseudo the current pseudo, which differs from the handle once the member renames
 * @param handle the pseudo as the text has it, which the client highlights. Always sent, but optional in the contract: the
 *               messages and drafts a device stored before this field existed must still read.
 */
public record DirectMentionResponse(long id, String pseudo, @Nullable String avatarUrl,
        @Schema(defaultValue = "false") boolean deleted, @JsonInclude(JsonInclude.Include.NON_NULL) String handle) {

    static DirectMentionResponse from(UserCardProjection card, String handle) {
        return new DirectMentionResponse(card.id(), card.pseudo(), card.avatarUrl(), card.deleted(), handle);
    }
}

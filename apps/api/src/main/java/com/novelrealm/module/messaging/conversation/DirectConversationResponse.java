package com.novelrealm.module.messaging.conversation;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.messaging.history.DirectMessageResponse;
import com.novelrealm.module.messaging.projection.DirectMemberResponse;

public record DirectConversationResponse(long id, DirectMemberResponse member, ConversationStatus status,
        boolean muted, boolean pinned, boolean archived, @Schema(defaultValue = "false") boolean closed,
        long unreadCount, @Nullable DirectMessageResponse lastMessage) {

    public enum ConversationStatus { DRAFT, ACTIVE, INCOMING_REQUEST, OUTGOING_REQUEST }
}

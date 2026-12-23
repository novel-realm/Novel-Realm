package com.novelrealm.module.messaging.history;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.messaging.composition.MessageKind;
import com.novelrealm.module.messaging.share.MessagePostResponse;
import com.novelrealm.module.messaging.share.MessageShareResponse;

public record DirectMessageResponse(long id, long conversationId, long senderId, @Nullable UUID clientId, MessageKind kind,
        @Nullable String text, @Nullable String gifUrl, @Nullable String gifPreviewUrl, @Nullable String gifId,
        @Nullable Integer gifWidth, @Nullable Integer gifHeight, @Nullable MessageShareResponse share, @Nullable MessagePostResponse post,
        @Nullable ReplyResponse reply,
        List<DirectMentionResponse> mentions, List<ReactionResponse> reactions, Instant createdAt, @Nullable Instant editedAt,
        boolean removed, @Nullable DeliveryStatus status) {

    public enum DeliveryStatus { SENT, DELIVERED, SEEN }
    public record ReactionResponse(long userId, String emoji) {}
    public record ReplyResponse(long id, long senderId, MessageKind kind, @Nullable String excerpt, boolean removed) {}
}

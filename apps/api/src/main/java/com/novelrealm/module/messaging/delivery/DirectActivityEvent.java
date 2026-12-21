package com.novelrealm.module.messaging.delivery;

import org.jspecify.annotations.Nullable;

public record DirectActivityEvent(long recipientId, long actorId, long conversationId, @Nullable Long messageId) {
    public record ReactionRemoved(long recipientId, long messageId) {}
}

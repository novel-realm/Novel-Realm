package com.novelrealm.module.messaging.delivery;

import org.jspecify.annotations.Nullable;

public record DirectActivityEvent(long recipientId, long actorId, long conversationId, @Nullable Long messageId) {

    public record ReactionRemoved(long recipientId, long messageId) {}

    /** The member removed messages of the conversation, or muted it: the bell may no longer show what it announced. */
    public record NoticesChanged(long recipientId, long conversationId) {}
}

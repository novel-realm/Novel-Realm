package com.novelrealm.module.messaging.access;

import org.jspecify.annotations.Nullable;

public record ConversationAccessProjection(long id, long viewer, long peer, @Nullable Long firstSender,
        String state, String peerState, boolean closed, boolean blocked) {

    public boolean accepted() {
        return firstSender != null && state.equals("ACTIVE") && peerState.equals("ACTIVE");
    }

    public boolean outgoingRequest() {
        return firstSender != null && firstSender == viewer && !peerState.equals("ACTIVE");
    }
}

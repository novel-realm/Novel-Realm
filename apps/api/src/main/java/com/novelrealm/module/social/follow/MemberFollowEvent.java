package com.novelrealm.module.social.follow;

import java.util.Collection;

public record MemberFollowEvent(long followId, long recipientId, long actorId, FollowNoticeKind kind) {

    public enum FollowNoticeKind { NEW_FOLLOWER, FOLLOW_REQUEST, FOLLOW_REQUEST_ACCEPTED }

    public record AlertsChanged(long followId) {}

    /**
     * What was announced of these follows no longer stands: their request was answered, or they are about to end.
     * Published before the rows go, since they take their notices with them.
     */
    public record Superseded(Collection<Long> followIds) {}
}

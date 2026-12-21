package com.novelrealm.module.social.feed;

import org.jspecify.annotations.Nullable;

public record PostActivityEvent(long recipientId, long actorId, long postId, @Nullable Long replyId) {
    public record LikeRemoved(long recipientId, long noticeId) {}
}

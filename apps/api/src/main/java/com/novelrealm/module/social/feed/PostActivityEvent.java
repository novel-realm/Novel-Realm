package com.novelrealm.module.social.feed;

import org.jspecify.annotations.Nullable;

public record PostActivityEvent(long recipientId, long actorId, long postId, @Nullable Long replyId) {

    public record LikeRemoved(long recipientId, long noticeId) {}

    /** The recipient no longer reads the reply: it is about to be removed, or they reported it. */
    public record ReplyWithdrawn(long recipientId, long replyId) {}

    /** The team hid the reply or brought it back: its notice stays, and shows with it. */
    public record ReplyVisibilityChanged(long replyId) {}

    /** The author is about to withdraw the post, and its likes with it. */
    public record PostWithdrawn(long recipientId, long postId) {}
}

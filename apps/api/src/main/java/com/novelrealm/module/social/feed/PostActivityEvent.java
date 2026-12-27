package com.novelrealm.module.social.feed;

import java.util.Set;

import org.jspecify.annotations.Nullable;

public record PostActivityEvent(long recipientId, long actorId, long postId) {

    /** A new post or comment. Recipients of a mention or a direct reply already have a stronger notice. */
    public record Published(long postId, @Nullable Long replyId, Set<Long> notified) {

        public Published {
            notified = Set.copyOf(notified);
        }
    }

    public record MentionsChanged(long postId, long authorId, Set<Long> added, Set<Long> removed) {

        public boolean changed() {
            return !added.isEmpty() || !removed.isEmpty();
        }
    }

    public record LikeRemoved(long recipientId, long noticeId) {}

    /** A report withdraws the reply from one bell, a deletion from every bell. */
    public record ReplyWithdrawn(@Nullable Long recipientId, long replyId) {}

    /** What {@code viewer}, or everyone, reads of the post changed: its notices stay, and phones read their words again. */
    public record PostVisibilityChanged(long postId, @Nullable Long viewer) {}

    public record AudienceChanged(long authorId) {}

    /** The team hid the reply or brought it back: its notice stays, and shows with it. */
    public record ReplyVisibilityChanged(long replyId) {}

    public record PostWithdrawn(long postId) {}
}

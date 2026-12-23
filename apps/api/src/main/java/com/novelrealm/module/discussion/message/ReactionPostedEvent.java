package com.novelrealm.module.discussion.message;

/**
 * A reader put an emoji, or a vote for, on the message of someone else: its author is told, in the transaction of the
 * gesture.
 *
 * @param reactorId the reader who reacted
 * @param message   the message reacted to, whose author is the one told
 */
public record ReactionPostedEvent(Long reactorId, MessagePostedEvent message) {

    /** The reader took an emoji or a vote for back, or voted against: nobody is told, and the notification follows. */
    public record Withdrawn(Long reactorId, MessagePostedEvent message) {}
}

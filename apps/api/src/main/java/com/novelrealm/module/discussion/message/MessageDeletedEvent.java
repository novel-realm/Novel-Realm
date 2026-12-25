package com.novelrealm.module.discussion.message;

/** The message whose notifications and their stored excerpts must leave the recipients' inboxes. */
public record MessageDeletedEvent(SourceKind kind, Long messageId) {

    /** The team hid the message or brought it back: its notifications stay stored, and the inboxes list them again with it. */
    public record VisibilityChanged(SourceKind kind, Long messageId) {
    }
}

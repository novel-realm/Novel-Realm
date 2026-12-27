package com.novelrealm.module.discussion.message;

/** The message whose notifications and their stored excerpts must leave the recipients' inboxes. */
public record MessageDeletedEvent(SourceKind kind, Long messageId) {

    /** The team hid, marked or brought back the message: its notifications stay stored, and the inboxes read them again. */
    public record VisibilityChanged(SourceKind kind, Long messageId) {
    }
}

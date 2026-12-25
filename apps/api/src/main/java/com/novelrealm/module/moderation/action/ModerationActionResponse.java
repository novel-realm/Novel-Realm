package com.novelrealm.module.moderation.action;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.SuspensionLengthType;

/**
 * A line of the log.
 *
 * @param detail     what the kind does not say: the new pseudo, or the chapter a post waits for
 * @param suspension the length of the suspension decided with it, null without one and once the account of the member is deleted
 * @param admin      the pseudo of who did it, null once their account is deleted
 * @param undoable   whether it can still be undone
 * @param mail       what the member is told by mail, null when they are told nothing and once their account is deleted
 */
public record ModerationActionResponse(long id, ModerationActionKind kind, long memberId, String pseudo,
        @Nullable ReportReason reason, @Nullable String detail, @Nullable SuspensionLengthType suspension,
        @Nullable String admin, Instant doneAt, @Nullable Instant undoneAt, boolean undoable,
        @Nullable ActionMailResponse mail) {

    /** {@code waiting} is false for a mail that left, and for one that never will: undone, lifted, or a day late. */
    public record ActionMailResponse(String text, @Nullable Instant sentAt, boolean waiting) {}
}

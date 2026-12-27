package com.novelrealm.module.account.directory;

/** A member sent a report that waits for the team: published in its transaction, and not for one already waiting. */
public record ReportSubmittedEvent(long reportId) {
}

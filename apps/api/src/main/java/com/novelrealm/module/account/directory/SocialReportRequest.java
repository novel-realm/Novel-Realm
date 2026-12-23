package com.novelrealm.module.account.directory;

import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** A report names a reason, or describes it in words, or both, whatever it is about. */
public record SocialReportRequest(@Nullable ReportReason reasonCode,
        @Nullable @Size(max = 1000, message = "{SOCIAL_TEXT_TOO_LONG}") String reason) {

    public enum ReportReason { SPOILER, HARASSMENT, INAPPROPRIATE, SPAM, OTHER, IMPERSONATION }

    public @Nullable String code() {
        return reasonCode == null ? null : reasonCode.name();
    }

    public @Nullable String words() {
        return reason == null || reason.isBlank() ? null : reason.strip();
    }
}

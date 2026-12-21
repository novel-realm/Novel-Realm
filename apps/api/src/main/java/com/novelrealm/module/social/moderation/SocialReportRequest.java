package com.novelrealm.module.social.moderation;

import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** A report names a reason, or describes it in words, or both. */
public record SocialReportRequest(@Nullable ReportReason reasonCode,
        @Nullable @Size(max = 1000, message = "{SOCIAL_TEXT_TOO_LONG}") String reason) {

    public enum ReportReason { SPOILER, HARASSMENT, INAPPROPRIATE, SPAM, OTHER, IMPERSONATION }

    @Nullable String words() {
        return reason == null || reason.isBlank() ? null : reason.strip();
    }
}

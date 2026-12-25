package com.novelrealm.module.moderation.decision;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.SuspensionLengthType;

/** {@code message} is what the member is told by mail, null to tell them nothing. */
record SuspendMemberRequest(
        @NotNull(message = "{FIELD_REQUIRED}") SuspensionLengthType length,
        @NotNull(message = "{FIELD_REQUIRED}") ReportReason reason,
        @Nullable @Size(max = 1000, message = "{SOCIAL_TEXT_TOO_LONG}") String message) {

    @Nullable String words() {
        return message == null || message.isBlank() ? null : message.strip();
    }
}

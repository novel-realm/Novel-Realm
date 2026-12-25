package com.novelrealm.module.moderation.decision;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.SuspensionLengthType;
import com.novelrealm.module.moderation.casefile.ModerationMoveKind;

/**
 * What a moderator decides about a case.
 *
 * @param chapter    the number of the chapter a post waits for, with {@code HIDE_UNTIL_CHAPTER} alone
 * @param suspension how long the member is suspended as well, null for not at all
 * @param message    what the member is told by mail, null to tell them nothing
 */
record ModerationDecisionRequest(
        @NotNull(message = "{FIELD_REQUIRED}") ModerationMoveKind move,
        @NotNull(message = "{FIELD_REQUIRED}") ReportReason reason,
        @Nullable @Positive(message = "{INVALID_ID}") Long chapter,
        @Nullable SuspensionLengthType suspension,
        @Nullable @Size(max = 1000, message = "{SOCIAL_TEXT_TOO_LONG}") String message) {

    @Nullable String words() {
        return message == null || message.isBlank() ? null : message.strip();
    }
}

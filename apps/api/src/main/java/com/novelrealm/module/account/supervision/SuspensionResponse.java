package com.novelrealm.module.account.supervision;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

/** A suspension in force. {@code endsAt} is null for a final one. */
public record SuspensionResponse(long id, ReportReason reason, Instant startedAt, @Nullable Instant endsAt) {}

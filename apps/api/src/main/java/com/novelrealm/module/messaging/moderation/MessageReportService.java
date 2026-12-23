package com.novelrealm.module.messaging.moderation;

import java.time.Instant;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.sending.MessageWriterService;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
class MessageReportService {

    private static final RowMapper<DirectReportResponse> REPORTS =
            new SimplePropertyRowMapper<>(DirectReportResponse.class);

    private final CommunityReportService reports;
    private final JdbcClient jdbc;
    private final MessagingAccessService access;
    private final MessageWriterService messages;

    MessageReportService(
            CommunityReportService reports,
            JdbcClient jdbc, MessagingAccessService access, MessageWriterService messages) {
        this.reports = reports;
        this.jdbc = jdbc;
        this.access = access;
        this.messages = messages;
    }

    @Transactional
    void report(long viewer, long conversation, @Nullable Long message, SocialReportRequest request) {
        var context = access.lock(viewer, conversation);

        if (context.firstSender() == null || (message != null && messages.requireMessage(viewer, conversation, message).senderId() == viewer)) {
            throw MessagingAccessService.invalid(MessagingErrorKind.REPORT_TARGET_REQUIRED);
        }

        SocialReportRequest report = typed(request);

        if (message == null) {
            reports.submit(viewer, context.peer(), Target.CONVERSATION, conversation, null, report.code(), report.words());
        } else {
            reports.submit(viewer, context.peer(), Target.MESSAGE, message, conversation, report.code(), report.words());
        }
    }

    /** The app up to 1.11.0 sends the code of the reason it offers as the words of the report. */
    private static SocialReportRequest typed(SocialReportRequest request) {
        if (request.reasonCode() != null) {
            return request;
        }

        String words = request.words();

        return switch (words) {
            case "HARASSMENT", "INAPPROPRIATE", "SPAM", "OTHER" -> new SocialReportRequest(ReportReason.valueOf(words), null);
            case null, default -> request;
        };
    }

    CursorPageResponse<DirectReportResponse> unresolved(@Nullable String cursor, int limit) {
        var rows = jdbc.sql("""
                SELECT coalesce(legacy_dm_id, id) AS id, reporter_id, conversation_id,
                    CASE WHEN kind = 'MESSAGE' THEN target_id END AS message_id,
                    coalesce(reason, reason_code, 'OTHER') AS reason, created_at FROM social_report
                WHERE conversation_id IS NOT NULL AND reviewed_at IS NULL AND coalesce(legacy_dm_id, id) < ?
                ORDER BY coalesce(legacy_dm_id, id) DESC LIMIT ?
                """).params(CursorPageResponse.before(cursor), CursorPageResponse.limit(limit) + 1).query(REPORTS).list();

        return CursorPageResponse.from(rows, limit, row -> row, row -> Long.toString(row.id()));
    }

    void review(long report) {
        if (jdbc.sql("UPDATE social_report SET reviewed_at = coalesce(reviewed_at, now()) WHERE conversation_id IS NOT NULL AND coalesce(legacy_dm_id, id) = ?").param(report).update() == 0) {
            throw MessagingAccessService.unavailable();
        }
    }

    record DirectReportResponse(long id, long reporterId, long conversationId, @Nullable Long messageId, String reason, Instant createdAt) {}
}

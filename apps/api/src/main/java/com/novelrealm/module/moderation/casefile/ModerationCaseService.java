package com.novelrealm.module.moderation.casefile;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.moderation.casefile.ModerationCaseDetailResponse.CaseMemberResponse;
import com.novelrealm.module.moderation.casefile.ModerationCaseDetailResponse.CaseReportResponse;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.CursorPageResponse;

/** Reads the open reports, one case per target. */
@Service
@Transactional(readOnly = true)
class ModerationCaseService {

    private final JdbcClient jdbc;
    private final OpenCaseService cases;
    private final CaseThreadService threads;
    private final MemberSupervisionService members;
    private final MemberSuspensionService suspensions;

    ModerationCaseService(JdbcClient jdbc, OpenCaseService cases, CaseThreadService threads, MemberSupervisionService members,
            MemberSuspensionService suspensions) {
        this.jdbc = jdbc;
        this.cases = cases;
        this.threads = threads;
        this.members = members;
        this.suspensions = suspensions;
    }

    CursorPageResponse<ModerationCaseResponse> openCases(@Nullable String cursor, int limit) {
        long after = cursor == null ? 0 : CursorPageResponse.before(cursor);
        var rows = cases.waiting(after, CursorPageResponse.limit(limit) + 1);

        return CursorPageResponse.from(rows, limit, OpenCaseService.WaitingCase::summary, row -> Long.toString(row.oldestReport()));
    }

    ModerationCaseDetailResponse openCase(long id) {
        OpenCaseProjection open = cases.find(id).orElseThrow(() -> new ApiException(ModerationErrorKind.CASE_NOT_OPEN));
        CasePlaceProjection place = open.place();
        int images = jdbc.sql("SELECT count(*) FROM report_attachment WHERE report_id = ?").param(open.oldestReport())
                .query(Integer.class).single();

        return new ModerationCaseDetailResponse(open.summary(), place.novelId(), place.novelTitle(), place.chapter(),
                place.chapters(), threads.around(open), reports(open), images, member(open.summary().memberId()), moves(open));
    }

    /** A report about an administrator is only settled: nothing else applies to one. */
    private List<ModerationMoveKind> moves(OpenCaseProjection open) {
        return members.isAdministrator(open.summary().memberId()) ? List.of(ModerationMoveKind.DISMISS) : open.moves();
    }

    private List<CaseReportResponse> reports(OpenCaseProjection open) {
        Target kind = open.summary().kind();

        return jdbc.sql("""
                SELECT r.id, r.reporter_id, u.pseudo, coalesce(r.reason_code, 'OTHER') AS reason, r.reason AS detail,
                    (SELECT CAST(max(c.chapter_number) AS bigint) FROM member_chapter mc JOIN chapters c ON c.id = mc.chapter_id
                        WHERE mc.user_id = r.reporter_id AND c.novel_id = :novel
                            AND (mc.last_read_at IS NOT NULL OR mc.finished_at IS NOT NULL)) AS read_up_to, r.created_at
                FROM social_report r JOIN users u ON u.id = r.reporter_id
                WHERE r.kind = :kind AND r.target_id = :target AND r.reviewed_at IS NULL AND r.expired_at IS NULL
                ORDER BY r.id
                """).param("novel", open.place().novelId()).param("kind", kind.name()).param("target", open.targetId())
                .query((row, index) -> new CaseReportResponse(row.getLong("id"), row.getLong("reporter_id"),
                        row.getString("pseudo"), ReportReason.valueOf(row.getString("reason")), row.getString("detail"),
                        row.getObject("read_up_to", Long.class), row.getTimestamp("created_at").toInstant())).list();
    }

    /** A rename, a new password or the end of a suspension helps a member and is no sanction, nor is a report dismissed. */
    private CaseMemberResponse member(long id) {
        SuspensionResponse suspension = suspensions.current(id).orElse(null);

        return jdbc.sql("""
                SELECT u.pseudo, u.created_at AT TIME ZONE 'UTC' AS joined_at,
                    (SELECT count(*) FROM insight_writing w WHERE w.user_id = u.id) AS messages,
                    (SELECT count(*) FROM moderation_action a WHERE a.member_id = u.id AND a.undone_at IS NULL
                        AND a.kind NOT IN ('DISMISSED', 'LIFTED_SUSPENSION', 'RENAMED', 'RESET_PASSWORD')) AS sanctions
                FROM users u WHERE u.id = ?
                """).param(id).query((row, index) -> new CaseMemberResponse(id, row.getString("pseudo"),
                        row.getTimestamp("joined_at").toInstant(), row.getLong("messages"), row.getLong("sanctions"),
                        suspension)).single();
    }
}

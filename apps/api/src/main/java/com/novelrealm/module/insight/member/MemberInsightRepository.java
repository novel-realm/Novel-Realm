package com.novelrealm.module.insight.member;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.novelrealm.module.insight.member.MemberInsightDetailResponse.MemberNovelInsightResponse;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** Reads the members and their novels, one query for a list. The titles a private profile reads stay in the database. */
@Repository
class MemberInsightRepository {

    private static final int RECENT_DAYS = 28;

    /**
     * The days of reading of the members, or of {@code :member} alone, and when each of their novels was last read, since
     * they joined. Clearing a history takes its moments away and leaves its days, whose first instant then stands for them.
     */
    private static final String READINGS = """
            WITH read_day AS MATERIALIZED (
                SELECT * FROM insight_reading WHERE CAST(:member AS bigint) IS NULL OR user_id = :member),
            last_read AS (
                SELECT moment.member_novel_id, max(moment.at) AS at
                FROM (SELECT mc.member_novel_id, greatest(mc.last_read_at, mc.finished_at) AS at
                    FROM member_chapter mc JOIN users u ON u.id = mc.user_id
                    WHERE (CAST(:member AS bigint) IS NULL OR mc.user_id = :member)
                        AND (greatest(mc.last_read_at, mc.finished_at) AT TIME ZONE 'UTC')::date >= u.created_at::date
                    UNION ALL
                    SELECT member_novel_id, day::timestamp AT TIME ZONE 'UTC' FROM read_day) moment
                GROUP BY moment.member_novel_id)
            """;

    private static final String MEMBERS = READINGS + """
            , shown AS (
                SELECT u.id, u.pseudo, p.joined_at, p.last_seen_at, coalesce(s.private_profile, false) AS private_profile,
                    CAST(:to AS date) - (p.joined_at AT TIME ZONE 'UTC')::date AS days_since_joined,
                    CAST(:to AS date) - (p.last_seen_at AT TIME ZONE 'UTC')::date AS days_since_seen
                FROM insight_presence p JOIN users u ON u.id = p.user_id
                LEFT JOIN social_preference s ON s.user_id = u.id
                WHERE (CAST(:team AS boolean) IS NULL OR u.team = :team)
                    AND (CAST(:member AS bigint) IS NULL OR u.id = :member)
                    AND (CAST(:source AS text) IS NULL OR u.id IN (
                        SELECT user_id FROM read_day WHERE source = :source AND day BETWEEN :from AND :to))),
            period AS (
                SELECT user_id, count(DISTINCT day) AS reading_days, sum(read_ms) AS reading_time,
                    sum(finished) AS finished_chapters
                FROM read_day WHERE day BETWEEN :from AND :to GROUP BY user_id),
            recent AS (
                SELECT shown.id AS user_id, array_agg(coalesce(spent.read_ms, 0)::bigint ORDER BY calendar.day) AS days
                FROM shown CROSS JOIN generate_series(CAST(:recentFrom AS timestamp), :to, interval '1 day') calendar(day)
                LEFT JOIN (SELECT user_id, day, sum(read_ms) AS read_ms FROM read_day GROUP BY user_id, day) spent
                    ON spent.user_id = shown.id AND spent.day = calendar.day::date
                GROUP BY shown.id),
            last_novel AS (
                SELECT DISTINCT ON (mn.user_id) mn.user_id, coalesce(n.title, mn.title) AS title,
                    coalesce(e.source, mn.source) AS source
                FROM last_read JOIN member_novel mn ON mn.id = last_read.member_novel_id
                LEFT JOIN novel_editions e ON e.id = mn.edition_id LEFT JOIN novels n ON n.id = e.novel_id
                ORDER BY mn.user_id, last_read.at DESC, mn.id DESC)
            SELECT shown.*, recent.days AS recent_days, coalesce(period.reading_days, 0) AS reading_days,
                coalesce(period.reading_time, 0) AS reading_time, coalesce(period.finished_chapters, 0) AS finished_chapters,
                last_novel.user_id IS NOT NULL AS opened, last_novel.source,
                CASE WHEN NOT shown.private_profile THEN last_novel.title END AS title,
                CASE WHEN EXISTS (SELECT 1 FROM member_suspension b WHERE b.user_id = shown.id AND b.lifted_at IS NULL
                        AND (b.ends_at IS NULL OR b.ends_at > now())) THEN 'SUSPENDED'
                    WHEN shown.days_since_joined < 7 THEN 'NEW' WHEN shown.days_since_seen < 7 THEN 'ACTIVE'
                    WHEN shown.days_since_seen < 21 THEN 'PAUSED' ELSE 'GONE' END AS status,
                (SELECT count(*) FROM member_novel mn WHERE mn.user_id = shown.id AND mn.favorite_at IS NOT NULL)
                    AS library_novels,
                (SELECT count(*) FROM insight_writing w WHERE w.user_id = shown.id AND w.day BETWEEN :from AND :to)
                    AS messages,
                (SELECT d.app_version FROM push_device d WHERE d.user_id = shown.id
                    ORDER BY d.last_seen_at DESC, d.id DESC LIMIT 1) AS app_version
            FROM shown JOIN recent ON recent.user_id = shown.id
            LEFT JOIN period ON period.user_id = shown.id LEFT JOIN last_novel ON last_novel.user_id = shown.id
            ORDER BY shown.last_seen_at DESC, shown.id DESC
            """;

    /** Leaves out what a member neither keeps nor read, such as a novel they took out of their library unopened. */
    private static final String NOVELS = READINGS + """
            SELECT CASE WHEN s.private_profile IS NOT TRUE THEN e.novel_id END AS novel_id,
                CASE WHEN s.private_profile IS NOT TRUE THEN coalesce(n.title, mn.title) END AS title,
                coalesce(e.source, mn.source) AS source, mn.favorite_at IS NOT NULL AS kept,
                greatest(reached.chapter, 0)::bigint AS chapter,
                (SELECT count(*) FROM chapters c WHERE c.edition_id = mn.edition_id) AS chapters,
                coalesce(spent.reading_days, 0) AS reading_days, coalesce(spent.read_ms, 0)::bigint AS reading_time_ms,
                last_read.at AS last_read_at
            FROM member_novel mn
            LEFT JOIN novel_editions e ON e.id = mn.edition_id LEFT JOIN novels n ON n.id = e.novel_id
            LEFT JOIN social_preference s ON s.user_id = mn.user_id
            LEFT JOIN last_read ON last_read.member_novel_id = mn.id
            LEFT JOIN (
                SELECT member_novel_id, count(DISTINCT day) AS reading_days, sum(read_ms) AS read_ms
                FROM read_day GROUP BY member_novel_id) spent ON spent.member_novel_id = mn.id
            LEFT JOIN (
                SELECT mc.member_novel_id, max(coalesce(c.chapter_number, floor(mc.number))) AS chapter
                FROM member_chapter mc LEFT JOIN chapters c ON c.id = mc.chapter_id
                WHERE mc.user_id = :member AND member_read_at(mc) IS NOT NULL
                GROUP BY mc.member_novel_id) reached ON reached.member_novel_id = mn.id
            WHERE mn.user_id = :member
                AND (mn.favorite_at IS NOT NULL OR reached.chapter IS NOT NULL OR last_read.at IS NOT NULL)
            ORDER BY last_read.at DESC NULLS LAST, mn.id DESC
            """;

    private final JdbcClient jdbc;

    MemberInsightRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The members of a group, last seen first; with a source, those who read from it in the period. */
    List<MemberInsightResponse> members(InsightScopeRequest scope, @Nullable String source) {
        return members(scope.period()).param("team", scope.group().team()).param("source", source).param("member", null)
                .query(MemberInsightRepository::member).list();
    }

    Optional<MemberInsightResponse> member(InsightPeriodResponse period, long memberId) {
        return members(period).param("team", null).param("source", null).param("member", memberId)
                .query(MemberInsightRepository::member).optional();
    }

    MemberAccountProjection account(long memberId) {
        return jdbc.sql("""
                SELECT u.language, u.team, u.provider = 'LOCAL' AND u.password IS NOT NULL AS password_account,
                    (SELECT d.notifications_enabled FROM push_device d WHERE d.user_id = u.id
                        ORDER BY d.last_seen_at DESC, d.id DESC LIMIT 1) AS notifications_enabled,
                    (SELECT count(*) FROM insight_writing w WHERE w.user_id = u.id) AS written_messages
                FROM users u WHERE u.id = :member
                """).param("member", memberId).query(MemberAccountProjection.class).single();
    }

    List<MemberNovelInsightResponse> novels(long memberId) {
        return jdbc.sql(NOVELS).param("member", memberId).query(new SimplePropertyRowMapper<>(MemberNovelInsightResponse.class)).list();
    }

    private JdbcClient.StatementSpec members(InsightPeriodResponse period) {
        LocalDate recentFrom = period.to().minusDays(RECENT_DAYS - 1L);

        return jdbc.sql(MEMBERS).param("from", period.from()).param("to", period.to()).param("recentFrom", recentFrom);
    }

    private static MemberInsightResponse member(ResultSet row, int index) throws SQLException {
        return new MemberInsightResponse(row.getLong("id"), row.getString("pseudo"),
                MemberActivityStatus.valueOf(row.getString("status")),
                row.getObject("joined_at", OffsetDateTime.class).toInstant(),
                row.getObject("last_seen_at", OffsetDateTime.class).toInstant(), row.getBoolean("opened"),
                List.of((Long[]) row.getArray("recent_days").getArray()), row.getLong("reading_days"),
                row.getLong("reading_time"), row.getLong("finished_chapters"), row.getLong("library_novels"),
                row.getString("title"), row.getBoolean("private_profile"), row.getString("source"),
                row.getLong("messages"), row.getString("app_version"));
    }

    record MemberAccountProjection(@Nullable String language, boolean team, boolean passwordAccount,
            @Nullable Boolean notificationsEnabled, long writtenMessages) {}
}

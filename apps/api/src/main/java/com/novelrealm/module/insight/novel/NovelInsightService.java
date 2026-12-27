package com.novelrealm.module.insight.novel;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelReaderResponse;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelReviewResponse;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelSheetResponse;
import com.novelrealm.module.insight.novel.NovelInsightListResponse.NovelInsightResponse;
import com.novelrealm.module.insight.novel.NovelReaderService.NovelReader;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricFilterRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricResponse;
import com.novelrealm.module.insight.scope.MetricService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/** Ranks the novels of a period and details one of them. */
@Service
@Transactional(readOnly = true)
class NovelInsightService {

    private static final List<MetricKind> NOVEL_METRICS = List.of(MetricKind.READERS, MetricKind.READING_TIME,
            MetricKind.TIME_PER_READER, MetricKind.FINISHED_CHAPTERS, MetricKind.MESSAGES, MetricKind.REACTIONS);

    // The mapper query(NovelSheetResponse.class) uses, typed without the null of a single column.
    private static final RowMapper<NovelSheetResponse> SHEETS = new SimplePropertyRowMapper<>(NovelSheetResponse.class);

    private final JdbcClient jdbc;
    private final MetricService metrics;
    private final ChapterInsightService chapterInsights;
    private final NovelReaderService novelReaders;

    NovelInsightService(JdbcClient jdbc, MetricService metrics, ChapterInsightService chapterInsights,
            NovelReaderService novelReaders) {
        this.jdbc = jdbc;
        this.metrics = metrics;
        this.chapterInsights = chapterInsights;
        this.novelReaders = novelReaders;
    }

    /** The novels read in the period; a source narrows the reading and the libraries, not what members wrote. */
    NovelInsightListResponse novels(InsightScopeRequest scope, @Nullable String source) {
        MetricResponse readers = metrics.metrics(scope, new MetricFilterRequest(null, null, source),
                List.of(MetricKind.READERS)).getFirst();

        return new NovelInsightListResponse(scope.period(), readers.total(),
                ranked(scope, source, readers.previousTotal() != null));
    }

    /**
     * A novel over its whole life, and its figures over the period.
     *
     * @throws ApiException {@code RESOURCE_NOT_FOUND} when the catalogue holds no such novel
     */
    NovelInsightDetailResponse novel(InsightScopeRequest scope, long novelId) {
        Heading heading = heading(scope.group(), novelId);
        List<NovelReader> readers = novelReaders.readers(scope.group(), novelId);
        List<NovelReaderResponse> shown = readers.stream().filter(reader -> !reader.privateProfile())
                .map(NovelReader::shown).toList();

        return new NovelInsightDetailResponse(scope.period(), novelId, heading.title(), heading.author(),
                heading.chapters(), heading.rating(), readers.size(), heading.libraryMembers(),
                metrics.metrics(scope, MetricFilterRequest.ofNovel(novelId), NOVEL_METRICS),
                NovelReaderService.steps(readers, heading.chapters()), chapterInsights.chapters(scope, novelId), shown,
                reviews(scope.group(), novelId, shown), sheets(scope.group(), novelId));
    }

    private List<NovelInsightResponse> ranked(InsightScopeRequest scope, @Nullable String source, boolean compared) {
        InsightPeriodResponse period = scope.period();

        return jdbc.sql("""
                WITH read AS (
                    SELECT novel_key, novel_id, min(title) AS title,
                        array_agg(DISTINCT source) FILTER (WHERE day >= :from) AS sources,
                        count(DISTINCT user_id) FILTER (WHERE day >= :from) AS readers,
                        count(DISTINCT user_id) FILTER (WHERE day < :from) AS previous_readers,
                        sum(read_ms) FILTER (WHERE day >= :from) AS read_ms,
                        sum(finished) FILTER (WHERE day >= :from) AS finished
                    FROM insight_reading
                    WHERE day BETWEEN :previousFrom AND :to AND (CAST(:team AS boolean) IS NULL OR team = :team)
                      AND (CAST(:source AS text) IS NULL OR source = :source)
                    GROUP BY novel_key, novel_id
                ), held AS (
                    SELECT coalesce(e.novel_id::text, mn.source || ':' || mn.address) AS novel_key,
                        count(DISTINCT mn.user_id) FILTER (WHERE mn.favorite_at IS NOT NULL) AS members,
                        min(mn.author) AS author
                    FROM member_novel mn JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
                    LEFT JOIN novel_editions e ON e.id = mn.edition_id
                    WHERE (CAST(:team AS boolean) IS NULL OR u.team = :team)
                      AND (CAST(:source AS text) IS NULL OR coalesce(e.source, mn.source) = :source)
                    GROUP BY 1
                ), said AS (
                    SELECT novel_id, count(*) FILTER (WHERE kind <> 'REACTION') AS comments,
                        count(*) FILTER (WHERE kind = 'REACTION') AS reactions
                    FROM (SELECT novel_id, kind, day, team FROM insight_writing
                          UNION ALL SELECT novel_id, kind, day, team FROM insight_mark) fact
                    WHERE kind IN ('PASSAGE_COMMENT', 'CHAPTER_COMMENT', 'REVIEW', 'REACTION')
                      AND day BETWEEN :from AND :to AND (CAST(:team AS boolean) IS NULL OR team = :team)
                    GROUP BY novel_id
                )
                SELECT read.*, coalesce(n.title, read.title) AS shown_title,
                    nullif(coalesce(n.author, held.author), '') AS author, coalesce(held.members, 0) AS members,
                    coalesce(said.comments, 0) AS comments, coalesce(said.reactions, 0) AS reactions,
                    EXISTS (SELECT 1 FROM duplicated_novel d WHERE d.novel_id = read.novel_id) AS duplicated
                FROM read LEFT JOIN novels n ON n.id = read.novel_id LEFT JOIN held ON held.novel_key = read.novel_key
                LEFT JOIN said ON said.novel_id = read.novel_id
                WHERE read.readers > 0
                ORDER BY read.readers DESC, read.read_ms DESC, shown_title, read.novel_key
                """).param("from", period.from()).param("to", period.to())
                .param("previousFrom", period.from().minusDays(period.days())).param("team", scope.group().team())
                .param("source", source)
                .query((row, index) -> novelOf(row, compared)).list();
    }

    private static NovelInsightResponse novelOf(ResultSet row, boolean compared) throws SQLException {
        return new NovelInsightResponse(row.getObject("novel_id", Long.class), row.getString("shown_title"),
                row.getString("author"), List.of((String[]) row.getArray("sources").getArray()), row.getLong("readers"),
                compared ? row.getLong("previous_readers") : null, row.getLong("read_ms"), row.getLong("finished"),
                row.getLong("comments"), row.getLong("reactions"), row.getLong("members"),
                row.getBoolean("duplicated"));
    }

    private Heading heading(InsightGroupType group, long novelId) {
        return jdbc.sql("""
                SELECT n.title, n.author,
                    (SELECT coalesce(max(edition.held), 0) FROM (
                        SELECT count(*) AS held FROM chapters WHERE novel_id = n.id GROUP BY edition_id) edition) AS chapters,
                    (SELECT CAST(avg(r.rating) AS double precision) FROM review r
                     JOIN users u ON u.id = r.user_id AND u.deleted_at IS NULL WHERE r.novel_id = n.id) AS rating,
                    (SELECT count(DISTINCT mn.user_id) FROM member_novel mn JOIN novel_editions e ON e.id = mn.edition_id
                     JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
                     WHERE e.novel_id = n.id AND mn.favorite_at IS NOT NULL
                       AND (CAST(:team AS boolean) IS NULL OR u.team = :team)) AS library_members
                FROM novels n WHERE n.id = :novel
                """).param("novel", novelId).param("team", group.team()).query(Heading.class).optional()
                .orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_NOT_FOUND));
    }

    /** Its reviews, newest first. A reviewer whose profile is private keeps how far they read to themselves. */
    private List<NovelReviewResponse> reviews(InsightGroupType group, long novelId, List<NovelReaderResponse> shown) {
        Map<Long, Long> chapters = shown.stream().filter(reader -> reader.chapter() > 0)
                .collect(Collectors.toMap(NovelReaderResponse::memberId, NovelReaderResponse::chapter));

        return jdbc.sql("""
                SELECT r.id, r.user_id, u.pseudo, r.rating, r.spoiler, coalesce(r.body, r.hidden_body) AS body,
                    r.created_at AT TIME ZONE 'UTC' AS written_at
                FROM review r JOIN users u ON u.id = r.user_id AND u.deleted_at IS NULL
                WHERE r.novel_id = :novel AND (CAST(:team AS boolean) IS NULL OR u.team = :team)
                ORDER BY r.created_at DESC, r.id DESC
                """).param("novel", novelId).param("team", group.team())
                .query((row, index) -> new NovelReviewResponse(row.getLong("id"), row.getLong("user_id"),
                        row.getString("pseudo"), row.getInt("rating"), row.getString("body"),
                        chapters.get(row.getLong("user_id")),
                        row.getObject("written_at", OffsetDateTime.class).toInstant(), row.getBoolean("spoiler"))).list();
    }

    private List<NovelSheetResponse> sheets(InsightGroupType group, long novelId) {
        return jdbc.sql("""
                SELECT e.novel_id, e.source, e.language, e.novel_id = :novel AS current,
                    (SELECT count(DISTINCT mn.user_id) FROM member_novel mn
                     JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
                     WHERE mn.edition_id = e.id AND (CAST(:team AS boolean) IS NULL OR u.team = :team)
                       AND (EXISTS (SELECT 1 FROM insight_reading r WHERE r.member_novel_id = mn.id)
                         OR EXISTS (SELECT 1 FROM member_chapter mc WHERE mc.member_novel_id = mn.id
                                    AND (mc.last_read_at AT TIME ZONE 'UTC')::date >= u.created_at::date))) AS readers,
                    (SELECT count(*) FROM insight_writing w JOIN chapters c ON c.id = w.chapter_id
                     WHERE c.edition_id = e.id AND w.kind IN ('PASSAGE_COMMENT', 'CHAPTER_COMMENT')
                       AND (CAST(:team AS boolean) IS NULL OR w.team = :team)) AS comments,
                    (SELECT count(*) FROM insight_writing w WHERE w.novel_id = e.novel_id AND w.kind = 'REVIEW'
                       AND (CAST(:team AS boolean) IS NULL OR w.team = :team)) AS reviews
                FROM novel_editions e
                WHERE e.novel_id = :novel OR e.novel_id IN (
                    SELECT twin.novel_id FROM duplicated_novel own JOIN duplicated_novel twin USING (title_key)
                    WHERE own.novel_id = :novel)
                ORDER BY current DESC, readers DESC, comments DESC, e.id
                """).param("novel", novelId).param("team", group.team()).query(SHEETS).list();
    }

    private record Heading(String title, String author, long chapters, @Nullable Double rating, long libraryMembers) {}
}

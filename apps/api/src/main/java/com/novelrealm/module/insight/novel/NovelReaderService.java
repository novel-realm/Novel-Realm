package com.novelrealm.module.insight.novel;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelReaderResponse;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.ReadingStepResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;

/** Follows the members who opened a novel since they joined: how far each went, and where they stop. */
@Service
@Transactional(readOnly = true)
class NovelReaderService {

    private static final int DAYS_BEFORE_STOPPED = 14;

    private static final long LONGEST_SHORT_NOVEL = 200;
    private static final long[] SHORT_NOVEL_STEPS = {5, 10, 20, 50, 100};
    private static final long[] LONG_NOVEL_STEPS = {10, 50, 100, 200, 500, 1000, 2000};

    private final JdbcClient jdbc;

    NovelReaderService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Everyone who opened the novel, most reading time first. A chapter counts from the day its reader joined, as a day of
     * {@code insight_reading} does, and the source is the one they read it from last.
     */
    List<NovelReader> readers(InsightGroupType group, long novelId) {
        return jdbc.sql("""
                WITH held AS (
                    SELECT mn.id, mn.user_id, u.pseudo, u.created_at::date AS joined, e.source,
                        mn.favorite_at IS NOT NULL AS kept
                    FROM member_novel mn JOIN novel_editions e ON e.id = mn.edition_id
                    JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
                    WHERE e.novel_id = :novel AND (CAST(:team AS boolean) IS NULL OR u.team = :team)
                ), opened AS (
                    SELECT held.id, max(c.chapter_number) AS chapter, max(opening.at) AS last_at
                    FROM held JOIN member_chapter mc ON mc.member_novel_id = held.id
                    LEFT JOIN chapters c ON c.id = mc.chapter_id
                    CROSS JOIN LATERAL (SELECT greatest(mc.last_read_at, (SELECT max(f.finished_at)
                        FROM member_chapter_finish f WHERE f.member_chapter_id = mc.id)) AS at) opening
                    WHERE (opening.at AT TIME ZONE 'UTC')::date >= held.joined
                    GROUP BY held.id
                ), read AS (
                    SELECT user_id, sum(read_ms) AS read_ms, count(DISTINCT day) AS days, max(day) AS last_day
                    FROM insight_reading WHERE novel_id = :novel GROUP BY user_id
                ), written AS (
                    SELECT user_id, count(*) AS comments FROM insight_writing
                    WHERE novel_id = :novel AND kind IN ('PASSAGE_COMMENT', 'CHAPTER_COMMENT', 'REVIEW') GROUP BY user_id
                )
                SELECT held.user_id, held.pseudo, coalesce(p.private_profile, false) AS private_profile,
                    (array_agg(held.source ORDER BY opened.last_at DESC NULLS LAST, held.id))[1] AS source,
                    coalesce(max(opened.chapter), 0) AS chapter, coalesce(max(read.read_ms), 0) AS read_ms,
                    coalesce(max(read.days), 0) AS days, coalesce(max(written.comments), 0) AS comments,
                    bool_or(held.kept) AS kept, max(opened.last_at) AS last_at,
                    greatest((max(opened.last_at) AT TIME ZONE 'UTC')::date, max(read.last_day)) >= :reading AS reading
                FROM held LEFT JOIN opened ON opened.id = held.id LEFT JOIN read ON read.user_id = held.user_id
                LEFT JOIN written ON written.user_id = held.user_id
                LEFT JOIN social_preference p ON p.user_id = held.user_id
                GROUP BY held.user_id, held.pseudo, p.private_profile
                HAVING max(opened.last_at) IS NOT NULL OR max(read.days) > 0
                ORDER BY read_ms DESC, last_at DESC NULLS LAST, held.user_id
                """).param("novel", novelId).param("team", group.team())
                .param("reading", LocalDate.now(ZoneOffset.UTC).minusDays(DAYS_BEFORE_STOPPED - 1L))
                .query((row, index) -> {
                    OffsetDateTime lastAt = row.getObject("last_at", OffsetDateTime.class);
                    var shown = new NovelReaderResponse(row.getLong("user_id"), row.getString("pseudo"),
                            row.getString("source"), row.getLong("chapter"), row.getLong("read_ms"), row.getLong("days"),
                            row.getLong("comments"), row.getBoolean("kept"), lastAt == null ? null : lastAt.toInstant());

                    return new NovelReader(shown, row.getBoolean("private_profile"), row.getBoolean("reading"));
                }).list();
    }

    /** Cuts a novel in ranges of chapters, up to the one its furthest reader reached. */
    static List<ReadingStepResponse> steps(List<NovelReader> readers, long chapters) {
        long furthest = readers.stream().mapToLong(reader -> reader.shown().chapter()).max().orElse(0);
        long last = Math.max(chapters, furthest);
        long[] bounds = last > LONGEST_SHORT_NOVEL ? LONG_NOVEL_STEPS : SHORT_NOVEL_STEPS;
        List<ReadingStepResponse> steps = new ArrayList<>();
        long from = 1;

        for (long to : LongStream.concat(LongStream.of(bounds).filter(bound -> bound < last), LongStream.of(last)).toArray()) {
            if (from <= furthest) {
                steps.add(step(readers, from, to));
            }

            from = to + 1;
        }

        return List.copyOf(steps);
    }

    private static ReadingStepResponse step(List<NovelReader> readers, long from, long to) {
        List<NovelReader> reached = readers.stream()
                .filter(reader -> reader.shown().chapter() >= from && reader.shown().chapter() <= to).toList();
        long reading = reached.stream().filter(NovelReader::stillReading).count();

        return new ReadingStepResponse(from, to, reached.size(), reading, reached.size() - reading);
    }

    /** A reader as the page shows them, unless their profile is private. Their chapter is 0 while none is known. */
    record NovelReader(NovelReaderResponse shown, boolean privateProfile, boolean stillReading) {}
}

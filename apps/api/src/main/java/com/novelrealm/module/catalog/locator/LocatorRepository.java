package com.novelrealm.module.catalog.locator;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The locators of many works or chapters, one query for each list. */
@Repository
class LocatorRepository {

    /**
     * Each id asked, followed through the merges to the work that holds its editions now, with the default edition of
     * that work: the one stored with it, before those merges brought in.
     */
    private static final String NOVELS = """
            WITH RECURSIVE chain(asked, novel_id, depth) AS (
                SELECT DISTINCT asked.id, asked.id, 0 FROM unnest(CAST(:ids AS bigint[])) AS asked(id)
                UNION ALL
                SELECT chain.asked, merge.kept_novel_id, chain.depth + 1
                FROM chain JOIN work_merge merge ON merge.absorbed_novel_id = chain.novel_id),
            current AS (
                SELECT DISTINCT ON (asked) asked, novel_id FROM chain ORDER BY asked, depth DESC)
            SELECT current.asked, n.id, e.id AS edition_id, e.source, e.address, e.language, n.title,
                   n.cover_image_url, n.author
            FROM current
            JOIN novels n ON n.id = current.novel_id
            CROSS JOIN LATERAL (
                SELECT id, source, address, language FROM novel_editions
                WHERE novel_id = n.id ORDER BY merged_at ASC NULLS FIRST, id LIMIT 1) AS e
            """;

    /**
     * Each chapter with the edition that holds it, in the work that holds that edition now: a chapter keeps its id and
     * its edition through a merge, and the edition moves to the kept work.
     */
    private static final String CHAPTERS = """
            SELECT c.id, c.address, c.source_number, c.chapter_number, c.title, n.id AS novel_id,
                   e.id AS edition_id, e.source, e.address AS novel_address, e.language, n.title AS novel_title,
                   n.cover_image_url, n.author
            FROM chapters c
            JOIN novel_editions e ON e.id = c.edition_id
            JOIN novels n ON n.id = e.novel_id
            WHERE c.id = ANY (CAST(:ids AS bigint[]))
            """;

    /** Each edition asked, in the work that holds it now: an edition keeps its id when a merge moves it. */
    private static final String EDITIONS = """
            SELECT e.id AS edition_id, n.id, e.source, e.address, e.language, n.title, n.cover_image_url
            FROM novel_editions e
            JOIN novels n ON n.id = e.novel_id
            WHERE e.id = ANY (CAST(:ids AS bigint[]))
            """;

    private final JdbcClient jdbc;

    LocatorRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Map<Long, LocatorProjection.NovelPlace> novels(Collection<Long> novelIds) {
        Map<Long, LocatorProjection.NovelPlace> located = new HashMap<>();

        jdbc.sql(NOVELS).param("ids", novelIds.toArray(Long[]::new), Types.ARRAY)
                .query(row -> {
                    located.put(row.getLong("asked"), new LocatorProjection.NovelPlace(novelOf(row), row.getString("author")));
                });

        return located;
    }

    Map<Long, NovelRefResponse> editions(Collection<Long> editionIds) {
        Map<Long, NovelRefResponse> located = new HashMap<>();

        jdbc.sql(EDITIONS).param("ids", editionIds.toArray(Long[]::new), Types.ARRAY)
                .query(row -> {
                    located.put(row.getLong("edition_id"), novelOf(row));
                });

        return located;
    }

    Map<Long, LocatorProjection.ChapterPlace> chapters(Collection<Long> chapterIds) {
        Map<Long, LocatorProjection.ChapterPlace> located = new HashMap<>();

        jdbc.sql(CHAPTERS).param("ids", chapterIds.toArray(Long[]::new), Types.ARRAY)
                .query(row -> {
                    located.put(row.getLong("id"), placeOf(row));
                });

        return located;
    }

    private static NovelRefResponse novelOf(ResultSet row) throws SQLException {
        return new NovelRefResponse(row.getLong("id"), row.getLong("edition_id"), row.getString("source"),
                row.getString("address"), row.getString("language"), row.getString("title"),
                row.getString("cover_image_url"));
    }

    private static LocatorProjection.ChapterPlace placeOf(ResultSet row) throws SQLException {
        NovelRefResponse novel = new NovelRefResponse(row.getLong("novel_id"), row.getLong("edition_id"),
                row.getString("source"), row.getString("novel_address"), row.getString("language"),
                row.getString("novel_title"), row.getString("cover_image_url"));
        ChapterRefResponse chapter = new ChapterRefResponse(row.getLong("id"), row.getString("address"),
                row.getBigDecimal("source_number"), row.getInt("chapter_number"), row.getString("title"));

        var book = new LocatorProjection.NovelPlace(novel, row.getString("author"));

        return new LocatorProjection.ChapterPlace(book, chapter);
    }
}

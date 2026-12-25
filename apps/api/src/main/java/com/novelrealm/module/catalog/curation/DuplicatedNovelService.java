package com.novelrealm.module.catalog.curation;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.curation.DuplicatedNovelListResponse.DuplicatedNovelResponse;
import com.novelrealm.module.catalog.curation.DuplicatedNovelListResponse.DuplicatedWorkResponse;

/** Finds the works that have the same title. */
@Service
@Transactional(readOnly = true)
class DuplicatedNovelService {

    private static final Comparator<DuplicatedNovelResponse> MOST_READ_FIRST = Comparator
            .comparingLong((DuplicatedNovelResponse novel) ->
                    novel.works().stream().mapToLong(DuplicatedWorkResponse::readers).sum())
            .reversed().thenComparing(DuplicatedNovelResponse::title);

    private final JdbcClient jdbc;

    DuplicatedNovelService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The works to merge, under the title of the most discussed one, which comes first. None is a work a merge would
     * refuse: it refuses only the works a merge absorbed, whose rows are gone.
     */
    DuplicatedNovelListResponse duplicates() {
        return new DuplicatedNovelListResponse(works().stream()
                .collect(Collectors.groupingBy(TitledWork::titleKey, LinkedHashMap::new, Collectors.toList()))
                .values().stream().map(DuplicatedNovelService::novelOf).sorted(MOST_READ_FIRST).toList());
    }

    private List<TitledWork> works() {
        return jdbc.sql("""
                WITH opened AS (
                    SELECT e.novel_id, count(DISTINCT mn.user_id) AS readers
                    FROM member_novel mn JOIN novel_editions e ON e.id = mn.edition_id
                    JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
                    WHERE mn.id IN (SELECT member_novel_id FROM insight_reading)
                       OR EXISTS (SELECT 1 FROM member_chapter mc WHERE mc.member_novel_id = mn.id
                                  AND (mc.last_read_at AT TIME ZONE 'UTC')::date >= u.created_at::date)
                    GROUP BY e.novel_id
                ), written AS (
                    SELECT novel_id, count(*) FILTER (WHERE kind IN ('PASSAGE_COMMENT', 'CHAPTER_COMMENT')) AS comments,
                        count(*) FILTER (WHERE kind = 'REVIEW') AS reviews
                    FROM insight_writing GROUP BY novel_id
                )
                SELECT d.title_key, novel_title_key(n.author) AS author_key, n.id, n.title, n.author,
                    ARRAY(SELECT DISTINCT e.source FROM novel_editions e WHERE e.novel_id = n.id ORDER BY 1) AS sources,
                    coalesce(opened.readers, 0) AS readers, coalesce(written.comments, 0) AS comments,
                    coalesce(written.reviews, 0) AS reviews
                FROM duplicated_novel d JOIN novels n ON n.id = d.novel_id
                LEFT JOIN opened ON opened.novel_id = n.id LEFT JOIN written ON written.novel_id = n.id
                ORDER BY coalesce(written.comments, 0) + coalesce(written.reviews, 0) DESC, readers DESC, n.id
                """).query((row, index) -> new TitledWork(row.getString("title_key"), row.getString("author_key"),
                        new DuplicatedWorkResponse(row.getLong("id"), row.getString("title"), row.getString("author"),
                                List.of((String[]) row.getArray("sources").getArray()), row.getLong("readers"),
                                row.getLong("comments"), row.getLong("reviews")))).list();
    }

    /** A source that names no author says nothing against the others. */
    private static DuplicatedNovelResponse novelOf(List<TitledWork> works) {
        long authors = works.stream().map(TitledWork::authorKey).filter(author -> !author.isEmpty()).distinct().count();

        return new DuplicatedNovelResponse(works.getFirst().work().title(), authors <= 1,
                works.stream().map(TitledWork::work).toList());
    }

    /** A work under the letters of its title and of its author, which other sites write otherwise. */
    private record TitledWork(String titleKey, String authorKey, DuplicatedWorkResponse work) {}
}

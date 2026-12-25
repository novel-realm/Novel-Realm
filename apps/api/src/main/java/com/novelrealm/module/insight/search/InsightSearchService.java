package com.novelrealm.module.insight.search;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.search.InsightSearchResponse.FoundMemberResponse;
import com.novelrealm.module.insight.search.InsightSearchResponse.FoundNovelResponse;

/** Searches the members by pseudo and the novels by title or author. */
@Service
@Transactional(readOnly = true)
class InsightSearchService {

    private static final int SHORTEST_SEARCH = 2;
    private static final int MOST_FOUND = 5;

    private final JdbcClient jdbc;

    InsightSearchService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Finds the names that hold the words, whatever their case and accents, those that start with them first. */
    InsightSearchResponse search(String words) {
        String searched = words.strip();

        return new InsightSearchResponse(members(searched), novels(searched));
    }

    private List<FoundMemberResponse> members(String words) {
        return jdbc.sql("""
                SELECT u.id, u.pseudo FROM users u
                CROSS JOIN LATERAL (SELECT search_fold(u.pseudo) AS pseudo, search_fold(:words) AS words) folded
                WHERE u.deleted_at IS NULL AND length(folded.words) >= :shortest
                  AND strpos(folded.pseudo, folded.words) > 0
                ORDER BY starts_with(folded.pseudo, folded.words) DESC, folded.pseudo, u.id LIMIT :limit
                """).param("words", words).param("shortest", SHORTEST_SEARCH).param("limit", MOST_FOUND)
                .query((row, index) -> new FoundMemberResponse(row.getLong("id"), row.getString("pseudo"))).list();
    }

    private List<FoundNovelResponse> novels(String words) {
        return jdbc.sql("""
                SELECT n.id, n.title, n.author FROM novels n
                CROSS JOIN LATERAL (SELECT search_fold(n.title) AS title, search_fold(n.author) AS author,
                    search_fold(:words) AS words) folded
                WHERE length(folded.words) >= :shortest
                  AND (strpos(folded.title, folded.words) > 0 OR strpos(folded.author, folded.words) > 0)
                ORDER BY (starts_with(folded.title, folded.words) OR starts_with(folded.author, folded.words)) DESC,
                    folded.title, n.id LIMIT :limit
                """).param("words", words).param("shortest", SHORTEST_SEARCH).param("limit", MOST_FOUND)
                .query((row, index) -> new FoundNovelResponse(row.getLong("id"), row.getString("title"),
                        row.getString("author"))).list();
    }
}

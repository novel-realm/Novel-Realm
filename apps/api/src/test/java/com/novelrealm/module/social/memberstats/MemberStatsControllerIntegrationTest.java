package com.novelrealm.module.social.memberstats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class MemberStatsControllerIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.shared();

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private long author;
    private long viewer;
    private long novel;

    @BeforeEach
    void prepare() {
        // The column comes with the customisation of the profile; the test schema may predate it.
        jdbc.sql("ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS show_stats boolean NOT NULL DEFAULT false").update();
        author = member();
        viewer = member();
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        long chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'Title', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
        new MemberRows(jdbc).read(author, chapter);
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
        Works.remove(jdbc, List.of(novel));
    }

    @Test
    void theMemberSeesEveryFigureAndOthersOnlyWhatTheMemberShows() throws Exception {
        JsonNode own = call(author, "?period=ALL&tz=Europe/Paris", 200);

        assertThat(own.get("chaptersRead").asLong()).isEqualTo(1);
        assertThat(own.get("novelsCompleted").asLong()).isEqualTo(1);
        assertThat(own.get("currentStreak").asLong()).isEqualTo(1);
        assertThat(own.at("/topNovels/0/title").asString()).isEqualTo("Book");
        assertThat(own.at("/topNovels/0/novelRef/novelId").asLong()).isEqualTo(novel);
        call(viewer, "", 404);
        call(author, "?preview=true", 404);
        jdbc.sql("INSERT INTO social_preference(user_id, show_stats) VALUES (?, true)").param(author).update();

        JsonNode shown = call(viewer, "", 200);
        assertThat(shown.get("chaptersRead").asLong()).isEqualTo(1);
        assertThat(shown.get("currentStreak").isNull()).isTrue();
        assertThat(shown.get("days").isNull()).isTrue();
        assertThat(call(author, "?preview=true", 200).get("hours").isNull()).isTrue();
        call(author, "?tz=Mars/Olympus", 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SHELF", "FAVOURITE", "REVIEW", "COMMENT", "POST"})
    void aVisitorSeesTheMostReadNovelsTheMemberShowsElsewhereAndNoOther(String source) throws Exception {
        jdbc.sql("INSERT INTO social_preference(user_id, show_stats) VALUES (?, true)").param(author).update();
        assertThat(call(viewer, "", 200).get("topNovels").size()).isZero();
        assertThat(call(author, "?preview=true", 200).get("topNovels").size()).isZero();

        show(source);

        assertThat(call(viewer, "", 200).at("/topNovels/0/title").asString()).isEqualTo("Book");
        assertThat(call(viewer, "", 200).at("/topNovels/0/chapters").asLong()).isOne();
        assertThat(call(author, "?preview=true", 200).get("topNovels").size()).isOne();

        withdraw(source);

        assertThat(call(viewer, "", 200).get("topNovels").size()).isZero();
        assertThat(call(viewer, "", 200).get("chaptersRead").asLong()).isOne();
        assertThat(call(author, "", 200).get("topNovels").size()).isOne();
    }

    private void show(String source) {
        String insert = switch (source) {
            case "SHELF" -> {
                MemberRows rows = new MemberRows(jdbc);
                long shelf = rows.category(author, "Shared");
                rows.file(author, rows.library(author, rows.edition(novel)), shelf);
                jdbc.sql("UPDATE social_preference SET share_library = true WHERE user_id = ?").param(author).update();

                yield "INSERT INTO social_shared_shelf(user_id, shelf_id) SELECT :author, " + shelf + " WHERE :novel > 0";
            }
            case "FAVOURITE" -> "INSERT INTO social_showcase(user_id, novel_id, position) VALUES (:author, :novel, 1)";
            case "REVIEW" -> """
                    INSERT INTO review(user_id, novel_id, rating, created_at, updated_at) VALUES (:author, :novel, 4, now(), now())
                    """;
            case "COMMENT" -> """
                    INSERT INTO chapter_comment(chapter_id, user_id, body, is_spoiler, created_at, updated_at)
                    SELECT id, :author, 'Body', false, now(), now() FROM chapters WHERE novel_id = :novel
                    """;
            default -> "INSERT INTO social_post(author_id, kind, novel_id, body) VALUES (:author, 'NOTE', :novel, 'Hello')";
        };

        jdbc.sql(insert).param("author", author).param("novel", novel).update();
    }

    private void withdraw(String source) {
        jdbc.sql(switch (source) {
            case "SHELF" -> "UPDATE social_preference SET share_library = false WHERE user_id = ?";
            case "FAVOURITE" -> "DELETE FROM social_showcase WHERE user_id = ?";
            case "REVIEW" -> "DELETE FROM review WHERE user_id = ?";
            case "COMMENT" -> "UPDATE chapter_comment SET deleted_at = now() WHERE user_id = ?";
            default -> "UPDATE social_post SET hidden_at = now() WHERE author_id = ?";
        }).param(author).update();
    }

    @Test
    void aWorkReadInTwoEditionsIsOneWorkFinishedOnceOneOfThemIsReadToItsLastChapter() throws Exception {
        long merged = jdbc.sql("""
                INSERT INTO novel_editions (novel_id, source, address, language, merged_at)
                VALUES (?, 'romans', '/roman/' || ?, 'fr', now()) RETURNING id
                """).params(novel, novel).query(Long.class).single();
        List<Long> chapters = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT ?, ?, number, 'Title', now(), '/c/' || number FROM generate_series(1, 3) AS number RETURNING id
                """).params(novel, merged).query((row, index) -> row.getLong(1)).list();
        jdbc.sql("DELETE FROM member_chapter WHERE user_id = ?").param(author).update();
        new MemberRows(jdbc).read(author, chapters.getFirst());

        JsonNode started = call(author, "?period=ALL&tz=Europe/Paris", 200);
        assertThat(started.get("chaptersRead").asLong()).isOne();
        assertThat(started.get("novelsCompleted").asLong()).isZero();

        chapters.forEach(chapter -> new MemberRows(jdbc).read(author, chapter));
        JsonNode finished = call(author, "?period=ALL&tz=Europe/Paris", 200);

        assertThat(finished.get("chaptersRead").asLong()).isEqualTo(3);
        assertThat(finished.get("novelsCompleted").asLong()).isOne();
        assertThat(finished.get("topNovels").size()).isOne();
    }

    @Test
    void aNovelTheCatalogueDoesNotHoldCountsItsChaptersAndNothingElse() throws Exception {
        long row = jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, favorite_at, seq)
                VALUES (?, 'romans', '/roman/unknown', 'Unknown', now(), 100) RETURNING id
                """).param(author).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, finished_at, seq)
                VALUES (?, ?, '/roman/unknown/1', 'One', 1, true, now(), 101)
                """).params(row, author).update();

        JsonNode own = call(author, "?period=ALL&tz=Europe/Paris", 200);

        assertThat(own.get("chaptersRead").asLong()).isEqualTo(2);
        assertThat(own.get("novelsCompleted").asLong()).isOne();
        assertThat(own.get("topNovels").size()).isOne();
    }

    @Test
    void aChapterFinishedYesterdayAndTodayCountsOnBothDaysAndOnceAmongTheChapters() throws Exception {
        jdbc.sql("""
                INSERT INTO member_chapter_finish (member_chapter_id, finished_at)
                SELECT id, now() - ago * INTERVAL '1 day' FROM member_chapter, generate_series(0, 1) AS ago
                WHERE user_id = ?
                """).param(author).update();

        JsonNode own = call(author, "?period=ALL&tz=Europe/Paris", 200);

        assertThat(own.get("chaptersRead").asLong()).isOne();
        assertThat(own.get("readingDays").asLong()).isEqualTo(2);
        assertThat(own.get("currentStreak").asLong()).isEqualTo(2);
        assertThat(own.at("/topNovels/0/chapters").asLong()).isOne();
    }

    @Test
    void aChapterMarkedReadYesterdayAndOpenedTodayCountsOnBothDays() throws Exception {
        jdbc.sql("""
                UPDATE member_chapter SET read = true, finished_at = NULL, last_read_at = now(),
                    read_changed_at = CAST(EXTRACT(EPOCH FROM now() - INTERVAL '1 day') * 1000 AS bigint)
                WHERE user_id = ?
                """).param(author).update();

        JsonNode own = call(author, "?period=ALL&tz=Europe/Paris", 200);

        assertThat(own.get("chaptersRead").asLong()).isOne();
        assertThat(own.get("readingDays").asLong()).isEqualTo(2);
        assertThat(own.get("currentStreak").asLong()).isEqualTo(2);
    }

    @Test
    void theReadingTimeIsWhatTheDevicesSpentOnTheChaptersReadOrStarted() throws Exception {
        long row = jdbc.sql("SELECT member_novel_id FROM member_chapter WHERE user_id = ?").param(author)
                .query(Long.class).single();
        jdbc.sql("UPDATE member_chapter SET read_duration_ms = 180000 WHERE user_id = ?").param(author).update();
        jdbc.sql("""
                INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, last_read_at,
                                            last_read_changed_at, read_duration_ms, seq)
                VALUES (?, ?, '/c/2', 'Two', 2, false, now(), 1, 120000, 102)
                """).params(row, author).update();

        JsonNode own = call(author, "?period=ALL&tz=Europe/Paris", 200);

        assertThat(own.get("readingTimeMs").asLong()).isEqualTo(300_000);
        assertThat(own.get("chaptersRead").asLong()).isOne();
        assertThat(own.has("genres")).isFalse();
    }

    @Test
    void theFiguresOfEachYearSurviveAClearOfTheHistory() throws Exception {
        long novelRow = jdbc.sql("SELECT member_novel_id FROM member_chapter WHERE user_id = ?").param(author)
                .query(Long.class).single();
        jdbc.sql("""
                INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, read_changed_at, block,
                                            position_changed_at, last_read_changed_at, read_duration_ms, seq)
                SELECT ?, ?, address, 'Name', number, read, CASE WHEN read THEN cleared.ms ELSE 0 END, 3,
                       cleared.ms - days_ago * 86400000, cleared.ms, duration, 100 + number
                FROM (VALUES ('/c/2', 2, false, 0::bigint, 60000), ('/c/3', 3, false, 800, 3600000), ('/c/4', 4, true, 800, 0))
                         AS row(address, number, read, days_ago, duration),
                     (SELECT (extract(epoch FROM now()) * 1000)::bigint AS ms) cleared
                """).params(novelRow, author).update();

        JsonNode year = call(author, "?period=YEAR&tz=Europe/Paris", 200);
        JsonNode all = call(author, "?period=ALL&tz=Europe/Paris", 200);

        assertThat(year.get("readingTimeMs").asLong()).isEqualTo(60_000);
        assertThat(year.get("chaptersRead").asLong()).isOne();
        assertThat(all.get("readingTimeMs").asLong()).isEqualTo(3_660_000);
        assertThat(all.get("chaptersRead").asLong()).isEqualTo(2);
    }

    @Test
    void theTimeOfAChapterClearedWithoutAPositionIsDatedByNothing() throws Exception {
        long novelRow = jdbc.sql("SELECT member_novel_id FROM member_chapter WHERE user_id = ?").param(author)
                .query(Long.class).single();
        jdbc.sql("""
                INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, position_changed_at,
                                            last_read_changed_at, read_duration_ms, seq)
                VALUES (?, ?, '/c/2', 'Two', 2, false, extract(epoch FROM now()) * 1000,
                        extract(epoch FROM now()) * 1000, 3600000, 102)
                """).params(novelRow, author).update();

        assertThat(call(author, "?period=YEAR&tz=Europe/Paris", 200).get("readingTimeMs").asLong()).isZero();
        assertThat(call(author, "?period=ALL&tz=Europe/Paris", 200).get("readingTimeMs").asLong()).isEqualTo(3_600_000);
    }

    private JsonNode call(long member, String query, int expected) throws Exception {
        String response = mvc.perform(get("/api/members/" + author + "/stats" + query).with(user(email(member))))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    private long member() {
        String pseudo = "Reader" + UUID.randomUUID().toString().substring(0, 8);
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, pseudo + "@example.test").query(Long.class).single();
        users.add(id);

        return id;
    }

    private String email(long member) {
        return jdbc.sql("SELECT email FROM users WHERE id = ?").param(member).query(String.class).single();
    }
}

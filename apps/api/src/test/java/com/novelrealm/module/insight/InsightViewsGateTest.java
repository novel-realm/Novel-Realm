package com.novelrealm.module.insight;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;

/** The views the figures read. {@link Rows} writes what the tests of the figures count. */
@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
public class InsightViewsGateTest {

    @Autowired private JdbcClient jdbc;

    @Test
    void aDayOfReadingIsReadBackThroughTheView() {
        var rows = new Rows(jdbc);
        long member = rows.member("Reader", 10);
        long novel = rows.novel("Lantern City", "chikari", 5);
        long memberNovel = rows.opens(member, novel);
        rows.reads(memberNovel, 2, 60_000);
        rows.finishes(memberNovel, 3, 2);

        assertThat(jdbc.sql("SELECT novel_id, read_ms, finished FROM insight_reading WHERE user_id = ?").param(member)
                .query().singleRow()).containsEntry("novel_id", novel).containsEntry("read_ms", 60_000L)
                .containsEntry("finished", 1L);
    }

    @Test
    void theDaysReadInAnAbsorbedWorkAreThoseOfTheWorkItsEditionMovedTo() {
        var rows = new Rows(jdbc);
        long member = rows.member("Reader", 10);
        long kept = rows.novel("Lantern City", "chikari", 5);
        long absorbed = rows.novel("Lantern City", "romans", 5);
        rows.reads(rows.opens(member, absorbed), 2, 60_000);

        jdbc.sql("UPDATE novel_editions SET novel_id = ? WHERE novel_id = ?").params(kept, absorbed).update();

        assertThat(jdbc.sql("SELECT novel_id, read_ms FROM insight_reading WHERE user_id = ?").param(member).query()
                .singleRow()).containsEntry("novel_id", kept).containsEntry("read_ms", 60_000L);
    }

    @Test
    void aPhoneWhoseClockRunsAheadIsNotSeenInTheFuture() {
        var rows = new Rows(jdbc);
        long member = rows.member("Reader", 10);
        rows.finishes(rows.opens(member, rows.novel("Lantern City", "chikari", 5)), 3, -30);

        assertThat(jdbc.sql("SELECT last_seen_at <= now() FROM insight_presence WHERE user_id = ?").param(member)
                .query(Boolean.class).single()).isTrue();
    }

    /** Days are counted back from today in UTC: 0 is today. */
    public record Rows(JdbcClient jdbc) {

        public long member(String pseudo, int joinedDaysAgo) {
            return jdbc.sql("""
                    INSERT INTO users (pseudo, email, password, created_at, updated_at)
                    VALUES (?, ?, 'x', CAST(? AS timestamptz) AT TIME ZONE 'UTC', now() AT TIME ZONE 'UTC') RETURNING id
                    """).params(pseudo, UUID.randomUUID() + "@example.test", noon(joinedDaysAgo).toString())
                    .query(Long.class).single();
        }

        /** Its edition at {@code source} is in English and holds the chapters 1 to {@code chapters}. */
        public long novel(String title, String source, int chapters) {
            long novel = jdbc.sql("""
                    INSERT INTO novels (title, author, created_at, updated_at) VALUES (?, 'Writer', now(), now()) RETURNING id
                    """).param(title).query(Long.class).single();
            jdbc.sql("""
                    WITH edition AS (
                        INSERT INTO novel_editions (novel_id, source, address, language)
                        VALUES (:novel, :source, '/n/' || :novel, 'en') RETURNING id)
                    INSERT INTO chapters (novel_id, edition_id, chapter_number, title, address, created_at)
                    SELECT :novel, edition.id, number, 'Chapter ' || number, '/c/' || number, now()
                    FROM edition, generate_series(1, :chapters) number
                    """).param("novel", novel).param("source", source).param("chapters", chapters).update();

            return novel;
        }

        public long chapter(long novel, int number) {
            return jdbc.sql("SELECT id FROM chapters WHERE novel_id = ? AND chapter_number = ?").params(novel, number)
                    .query(Long.class).single();
        }

        /** The novel of a member, in their library, linked to its edition. */
        public long opens(long member, long novel) {
            return jdbc.sql("""
                    INSERT INTO member_novel (user_id, source, address, title, author, favorite_at, edition_id, seq)
                    SELECT ?, e.source, e.address, n.title, n.author, now(), e.id, 1
                    FROM novel_editions e JOIN novels n ON n.id = e.novel_id WHERE n.id = ? RETURNING id
                    """).params(member, novel).query(Long.class).single();
        }

        /** Time spent on a day, which alone tells no chapter. */
        public void reads(long memberNovel, int daysAgo, long millis) {
            jdbc.sql("""
                    INSERT INTO member_reading_day (member_novel_id, day, read_duration_ms) VALUES (?, ?, ?)
                    ON CONFLICT (member_novel_id, day) DO UPDATE
                    SET read_duration_ms = member_reading_day.read_duration_ms + excluded.read_duration_ms
                    """).params(memberNovel, LocalDate.now(ZoneOffset.UTC).minusDays(daysAgo), millis).update();
        }

        /** A chapter read to its end at noon that day. */
        public void finishes(long memberNovel, int number, int daysAgo) {
            Instant when = noon(daysAgo);
            jdbc.sql("""
                    WITH chapter AS (
                        INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, finished_at,
                            last_read_at, chapter_id, seq)
                        SELECT mn.id, mn.user_id, c.address, c.title, c.chapter_number, true, CAST(:at AS timestamptz),
                            CAST(:at AS timestamptz), c.id, 1
                        FROM member_novel mn JOIN chapters c ON c.edition_id = mn.edition_id AND c.chapter_number = :number
                        WHERE mn.id = :novel RETURNING id)
                    INSERT INTO member_chapter_finish (member_chapter_id, finished_at)
                    SELECT id, CAST(:at AS timestamptz) FROM chapter
                    """).param("novel", memberNovel).param("number", number).param("at", when.toString()).update();
        }

        public long comments(long member, long chapter, String body, int daysAgo) {
            return jdbc.sql("""
                    INSERT INTO chapter_comment (chapter_id, user_id, body, created_at, updated_at)
                    VALUES (:chapter, :member, :body, CAST(:at AS timestamptz) AT TIME ZONE 'UTC',
                        CAST(:at AS timestamptz) AT TIME ZONE 'UTC') RETURNING id
                    """).param("chapter", chapter).param("member", member).param("body", body)
                    .param("at", noon(daysAgo).toString()).query(Long.class).single();
        }

        public void joinsTeam(long member) {
            jdbc.sql("UPDATE users SET team = true WHERE id = ?").param(member).update();
        }

        private static Instant noon(int daysAgo) {
            return daysAgo == 0 ? Instant.now()
                    : LocalDate.now(ZoneOffset.UTC).minusDays(daysAgo).atTime(12, 0).toInstant(ZoneOffset.UTC);
        }

        /** Another edition of the novel at an address of its own, with the chapters 1 to {@code chapters}. */
        public void publishes(long novel, String source, String language, int chapters) {
            jdbc.sql("""
                    WITH edition AS (
                        INSERT INTO novel_editions (novel_id, source, address, language)
                        VALUES (:novel, :source, '/n/' || :novel || '/' || :language, :language) RETURNING id)
                    INSERT INTO chapters (novel_id, edition_id, chapter_number, title, address, created_at)
                    SELECT :novel, edition.id, number, 'Chapter ' || number, '/c/' || number, now()
                    FROM edition, generate_series(1, :chapters) number
                    """).param("novel", novel).param("source", source).param("language", language)
                    .param("chapters", chapters).update();
        }

        /** A novel of a member the catalogue does not hold, in their library. */
        public long opensUnknown(long member, String title, String source) {
            return jdbc.sql("""
                    INSERT INTO member_novel (user_id, source, address, title, author, favorite_at, seq)
                    VALUES (?, ?, '/unknown', ?, 'Writer', now(), 1) RETURNING id
                    """).params(member, source, title).query(Long.class).single();
        }

        /** A chapter opened at noon that day and left before its end. */
        public void leaves(long memberNovel, int number, int daysAgo) {
            jdbc.sql("""
                    INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, last_read_at, chapter_id, seq)
                    SELECT mn.id, mn.user_id, c.address, c.title, c.chapter_number, CAST(:at AS timestamptz), c.id, 1
                    FROM member_novel mn JOIN chapters c ON c.edition_id = mn.edition_id AND c.chapter_number = :number
                    WHERE mn.id = :novel
                    """).param("novel", memberNovel).param("number", number).param("at", noon(daysAgo).toString()).update();
        }

        /** A mark on a passage: a {@code REACTION}, a {@code QUOTE} or a {@code COMMENT} every reader sees. */
        public void annotates(long member, long chapter, String kind, int daysAgo) {
            jdbc.sql("""
                    INSERT INTO passage_annotation (chapter_id, user_id, block_index, text_hash, start_offset, end_offset,
                        kind, body, is_private, created_at)
                    VALUES (:chapter, :member, 0, 'hash', 0, 1, :kind, 'Body', :kind <> 'COMMENT',
                        CAST(:at AS timestamptz) AT TIME ZONE 'UTC')
                    """).param("chapter", chapter).param("member", member).param("kind", kind)
                    .param("at", noon(daysAgo).toString()).update();
        }

        /** {@code body} is null for a rating alone. */
        public void reviews(long member, long novel, int rating, @Nullable String body, int daysAgo) {
            jdbc.sql("""
                    INSERT INTO review (user_id, novel_id, rating, body, created_at, updated_at)
                    VALUES (:member, :novel, :rating, :body, CAST(:at AS timestamptz) AT TIME ZONE 'UTC',
                        CAST(:at AS timestamptz) AT TIME ZONE 'UTC')
                    """).param("member", member).param("novel", novel).param("rating", rating).param("body", body)
                    .param("at", noon(daysAgo).toString()).update();
        }

        /** A phone that showed up at noon that day, with a version of the app or without one. */
        public void phone(long member, @Nullable String version, int daysAgo, boolean notifications) {
            jdbc.sql("""
                    INSERT INTO push_device (user_id, token, notifications_enabled, app_version, created_at, last_seen_at)
                    VALUES (:member, :token, :notifications, :version, CAST(:at AS timestamptz), CAST(:at AS timestamptz))
                    """).param("member", member).param("token", UUID.randomUUID().toString())
                    .param("notifications", notifications).param("version", version)
                    .param("at", noon(daysAgo).toString()).update();
        }

        public void hidesProfile(long member) {
            jdbc.sql("INSERT INTO social_preference (user_id, private_profile) VALUES (?, true)").param(member).update();
        }
    }
}

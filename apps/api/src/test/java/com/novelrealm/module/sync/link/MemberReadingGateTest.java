package com.novelrealm.module.sync.link;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.PostgresContainerConfiguration;

/**
 * The spoiler gate of the database on the members' own rows, at the size of a heavy reader of a popular edition: a
 * page of the feed is answered from the index of the chapters each member read, whatever the number of their marks
 * and of the other readers. {@link MemberRows}
 * writes these rows for the other tests, as the sync of a device would.
 */
@DataJpaTest
@Import(PostgresContainerConfiguration.class)
public class MemberReadingGateTest {

    private static final int NOVELS = 300;
    private static final int CHIKARI_CHAPTERS = 1_432;
    private static final int CHAPTERS_PER_NOVEL = 38;
    private static final int CHIKARI_READ = 638;
    private static final int PAGE = 50;
    private static final int OTHER_READERS = 30;

    /** The page goes through 63 000 blocks with the index of read chapters, and through a million without it. */
    private static final long MOST_BLOCKS = 100_000;

    // A page of the feed: the posts of the members the viewer follows, newest first, each through the gate.
    private static final String FEED_PAGE = """
            EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)
            SELECT p.id, spoiler_open(:viewer, p.author_id, p.chapter_id, p.is_spoiler) AS open
            FROM social_post p WHERE p.author_id = :author
            ORDER BY p.published_at DESC, p.id DESC LIMIT :page
            """;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void aFeedPageOfAReaderOfTwelveThousandChaptersPassesTheGateThroughTheIndexOfReadChapters() {
        MemberRows rows = new MemberRows(jdbc);
        long viewer = rows.member("heavy-reader");
        long author = rows.member("heavy-author");
        long chikari = library(viewer);
        posts(author, chikari);
        otherReaders(chikari);
        jdbc.sql("ANALYZE chapters").update();
        jdbc.sql("ANALYZE member_chapter").update();
        jdbc.sql("ANALYZE member_novel").update();

        assertThat(jdbc.sql("SELECT count(*) FROM member_chapter WHERE user_id = ? AND read").param(viewer)
                .query(Long.class).single()).isEqualTo(12_000);

        feedPlan(viewer, author);
        String plan = feedPlan(viewer, author);

        assertThat(blocksRead(plan)).isLessThan(MOST_BLOCKS);
        assertThat(gatePlan(viewer, author)).contains("member_chapter_read");
    }

    /** The viewer's library: Chikari's long edition read to its middle, and 299 novels read to their end. */
    private long library(long viewer) {
        List<Long> novels = jdbc.sql("""
                INSERT INTO novels (title, author, created_at, updated_at)
                SELECT 'Bench ' || i, 'Author', now(), now() FROM generate_series(1, ?) AS i
                RETURNING id
                """).param(NOVELS).query((row, index) -> row.getLong(1)).list();
        long first = novels.getFirst();
        jdbc.sql("""
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, CASE WHEN id = :first THEN 'chikari' ELSE 'bench' END, '/novel/' || id, 'fr'
                FROM novels WHERE id = ANY (CAST(:ids AS bigint[]))
                """).param("first", first).param("ids", novels.toArray(Long[]::new), Types.ARRAY).update();
        jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, source_number, title, address, created_at)
                SELECT e.novel_id, e.id, i, i, 'Chapter ' || i, e.address || '/' || i, now()
                FROM novel_editions e
                CROSS JOIN LATERAL generate_series(1, CASE WHEN e.novel_id = :first THEN :long ELSE :short END) AS i
                WHERE e.novel_id = ANY (CAST(:ids AS bigint[]))
                """).param("first", first).param("long", CHIKARI_CHAPTERS).param("short", CHAPTERS_PER_NOVEL)
                .param("ids", novels.toArray(Long[]::new), Types.ARRAY).update();
        jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, favorite_at, favorite_changed_at, edition_id,
                                          seq)
                SELECT :viewer, e.source, e.address, 'Bench', now(), 1, e.id, row_number() OVER (ORDER BY e.id)
                FROM novel_editions e WHERE e.novel_id = ANY (CAST(:ids AS bigint[]))
                """).param("viewer", viewer).param("ids", novels.toArray(Long[]::new), Types.ARRAY).update();
        jdbc.sql("""
                INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, read_changed_at,
                                            chapter_id, seq)
                SELECT mn.id, :viewer, c.address, c.title, c.chapter_number, true, 1, c.id,
                       1000 + row_number() OVER (ORDER BY c.id)
                FROM member_novel mn JOIN chapters c ON c.edition_id = mn.edition_id
                WHERE mn.user_id = :viewer AND (c.novel_id <> :first OR c.chapter_number <= :read)
                """).param("viewer", viewer).param("first", first).param("read", CHIKARI_READ).update();

        return first;
    }

    /** Thirty other members who read the long edition to its end, as a popular edition has. */
    private void otherReaders(long novel) {
        jdbc.sql("""
                INSERT INTO users (pseudo, email, created_at, updated_at)
                SELECT 'other-reader-' || i, 'other-reader-' || i || '@member-rows.test', now(), now()
                FROM generate_series(1, :readers) AS i
                """).param("readers", OTHER_READERS).update();
        jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, favorite_at, favorite_changed_at, edition_id, seq)
                SELECT u.id, e.source, e.address, 'Bench', now(), 1, e.id, 1
                FROM users u JOIN novel_editions e ON e.novel_id = :novel WHERE u.pseudo LIKE 'other-reader-%'
                """).param("novel", novel).update();
        jdbc.sql("""
                INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, read_changed_at,
                                            chapter_id, seq)
                SELECT mn.id, mn.user_id, c.address, c.title, c.chapter_number, true, 1, c.id, 1 + c.chapter_number
                FROM member_novel mn JOIN chapters c ON c.edition_id = mn.edition_id
                WHERE mn.user_id IN (SELECT id FROM users WHERE pseudo LIKE 'other-reader-%')
                """).update();
    }

    /** A page of posts about the long edition, every one past the viewer's place, half of them marked spoilers. */
    private void posts(long author, long novel) {
        jdbc.sql("""
                INSERT INTO social_post (author_id, kind, novel_id, chapter_id, body, is_spoiler, published_at)
                SELECT :author, 'NOTE', :novel, c.id, 'Post', c.chapter_number % 2 = 0,
                       now() - make_interval(mins => c.chapter_number)
                FROM chapters c WHERE c.novel_id = :novel AND c.chapter_number > :read
                ORDER BY c.chapter_number LIMIT :page
                """).param("author", author).param("novel", novel).param("read", CHIKARI_READ - 10)
                .param("page", PAGE).update();
    }

    private String feedPlan(long viewer, long author) {
        return jdbc.sql(FEED_PAGE).param("viewer", viewer).param("author", author).param("page", PAGE)
                .query(String.class).single();
    }

    /**
     * The plan of the gate itself for one post, which the plan of the page cannot show: a SQL function holding
     * subqueries is planned on its own, once for any arguments, as a generic prepared statement is.
     */
    private String gatePlan(long viewer, long author) {
        String body = jdbc.sql("SELECT prosrc FROM pg_proc WHERE proname = 'spoiler_open'").query(String.class).single()
                .replaceAll("\\bviewer\\b", "\\$1").replaceAll("\\bauthor\\b", "\\$2")
                .replaceAll("\\bchapter\\b", "\\$3").replaceAll("\\bmarked\\b", "\\$4");
        long chapter = jdbc.sql("SELECT chapter_id FROM social_post WHERE author_id = ? ORDER BY id LIMIT 1")
                .param(author).query(Long.class).single();

        jdbc.sql("SET LOCAL plan_cache_mode = force_generic_plan").update();
        jdbc.sql("PREPARE gate (bigint, bigint, bigint, boolean) AS " + body).update();

        try {
            return jdbc.sql("EXPLAIN (FORMAT JSON) EXECUTE gate (%d, %d, %d, true)".formatted(viewer, author, chapter))
                    .query(String.class).single();
        } finally {
            jdbc.sql("DEALLOCATE gate").update();
        }
    }

    /** The blocks of 8 kB the whole page went through, in memory or on disk: the same on any machine, busy or not. */
    private static long blocksRead(String plan) {
        return firstNumber(plan, "Shared Hit Blocks") + firstNumber(plan, "Shared Read Blocks");
    }

    /** The value of the outermost node of the plan, which comes first and counts those under it. */
    private static long firstNumber(String plan, String key) {
        return Pattern.compile("\"" + key + "\": (\\d+)").matcher(plan).results()
                .map(match -> Long.parseLong(match.group(1))).findFirst().orElseThrow();
    }

    /**
     * The rows a member's devices sync, written for a test: a novel of their library at a catalogue edition, a chapter
     * they read or bookmarked, a category and what it holds. Each row takes the next seq of its member.
     */
    public static final class MemberRows {

        private static final String NEXT_SEQ = """
                INSERT INTO member_sync_state (user_id, last_seq) VALUES (?, 1)
                ON CONFLICT (user_id) DO UPDATE SET last_seq = member_sync_state.last_seq + 1 RETURNING last_seq
                """;

        private final JdbcClient jdbc;

        public MemberRows(JdbcClient jdbc) {
            this.jdbc = jdbc;
        }

        /** A member with this pseudo, for a test that has none. */
        public long member(String pseudo) {
            return jdbc.sql("""
                    INSERT INTO users (pseudo, email, created_at, updated_at)
                    VALUES (?, ? || '@member-rows.test', now(), now()) RETURNING id
                    """).params(pseudo, pseudo).query(Long.class).single();
        }

        /** The edition of a work the catalogue holds it in first, as a member opening the work reads it. */
        public long edition(long novel) {
            return jdbc.sql("SELECT id FROM novel_editions WHERE novel_id = ? ORDER BY merged_at NULLS FIRST, id LIMIT 1")
                    .param(novel).query(Long.class).single();
        }

        /** The novel at this edition in the member's library, added now, of no known status. */
        public long library(long user, long edition) {
            return library(user, edition, Instant.now(), 0);
        }

        /**
         * The novel at this edition in the member's library since this time, or out of it when the time is null, with
         * its status at the site as Mihon numbers it (1 ongoing, 2 completed, 0 unknown).
         */
        public long library(long user, long edition, @Nullable Instant favoriteAt, int status) {
            long seq = nextSeq(user);

            return jdbc.sql("""
                    INSERT INTO member_novel (user_id, source, address, title, author, status, favorite_at,
                                              favorite_changed_at, edition_id, seq)
                    SELECT :user, e.source, e.address, left(n.title, 255), n.author, :status, :favorite,
                           CASE WHEN CAST(:favorite AS timestamptz) IS NULL THEN 0 ELSE 1 END, e.id, :seq
                    FROM novel_editions e JOIN novels n ON n.id = e.novel_id WHERE e.id = :edition
                    ON CONFLICT (user_id, source, address) DO UPDATE SET favorite_at = EXCLUDED.favorite_at,
                        status = EXCLUDED.status, edition_id = EXCLUDED.edition_id, seq = EXCLUDED.seq
                    RETURNING id
                    """).param("user", user).param("edition", edition).param("status", status)
                    .param("favorite", favoriteAt == null ? null : favoriteAt.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                    .param("seq", seq).query(Long.class).single();
        }

        /** The member read this chapter now, from the start to its end. */
        public void read(long user, long chapter) {
            read(user, chapter, Instant.now());
        }

        /** The member finished this chapter at this time; its novel joins their rows out of the library if missing. */
        public void read(long user, long chapter, Instant at) {
            mark(user, chapter, true, false, at);
        }

        /** The member bookmarked this chapter, without reading it. */
        public void bookmark(long user, long chapter) {
            mark(user, chapter, false, true, null);
        }

        /** The member no longer counts this chapter as read, as a device unmarking it does. */
        public void unread(long user, long chapter) {
            jdbc.sql("UPDATE member_chapter SET read = false, seq = ? WHERE user_id = ? AND chapter_id = ?")
                    .params(nextSeq(user), user, chapter).update();
        }

        /** A live category of the member, after their others. */
        public long category(long user, String name) {
            long seq = nextSeq(user);

            return jdbc.sql("""
                    INSERT INTO member_category (user_id, uuid, name, name_changed_at, position, seq)
                    SELECT :user, gen_random_uuid(), :name, 1,
                           (SELECT coalesce(max(position) + 1, 0) FROM member_category WHERE user_id = :user), :seq
                    RETURNING id
                    """).param("user", user).param("name", name).param("seq", seq).query(Long.class).single();
        }

        /** Files a novel of the member's rows under their category. */
        public void file(long user, long memberNovel, long category) {
            jdbc.sql("""
                    INSERT INTO member_novel_category (member_novel_id, category_id, user_id, member, changed_at, seq)
                    VALUES (?, ?, ?, true, 1, ?)
                    """).params(memberNovel, category, user, nextSeq(user)).update();
        }

        private void mark(long user, long chapter, boolean read, boolean bookmark, @Nullable Instant at) {
            long edition = jdbc.sql("SELECT edition_id FROM chapters WHERE id = ?").param(chapter).query(Long.class)
                    .single();
            long novel = jdbc.sql("SELECT id FROM member_novel WHERE user_id = ? AND edition_id = ?")
                    .params(user, edition).query(Long.class).optional()
                    .orElseGet(() -> library(user, edition, null, 0));
            long seq = nextSeq(user);

            jdbc.sql("""
                    INSERT INTO member_chapter (member_novel_id, user_id, address, name, number, read, read_changed_at,
                                                bookmark, bookmark_changed_at, finished_at, last_read_at, chapter_id,
                                                seq)
                    SELECT :novel, :user, coalesce(c.address, '/chapter/' || c.id), left(c.title, 255),
                           c.chapter_number, :read, 1, :bookmark, 1, :at, :at, c.id, :seq
                    FROM chapters c WHERE c.id = :chapter
                    ON CONFLICT (member_novel_id, address) DO UPDATE SET read = member_chapter.read OR EXCLUDED.read,
                        bookmark = member_chapter.bookmark OR EXCLUDED.bookmark,
                        finished_at = coalesce(EXCLUDED.finished_at, member_chapter.finished_at),
                        last_read_at = coalesce(EXCLUDED.last_read_at, member_chapter.last_read_at), seq = EXCLUDED.seq
                    """).param("novel", novel).param("user", user).param("read", read).param("bookmark", bookmark)
                    .param("at", at == null ? null : at.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                    .param("seq", seq).param("chapter", chapter).update();
        }

        private long nextSeq(long user) {
            return jdbc.sql(NEXT_SEQ).param(user).query(Long.class).single();
        }
    }
}

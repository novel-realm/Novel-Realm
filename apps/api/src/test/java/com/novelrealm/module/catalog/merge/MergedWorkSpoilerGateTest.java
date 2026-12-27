package com.novelrealm.module.catalog.merge;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

/**
 * The spoiler gate of the database on a work a merge gave two editions: a chapter read opens what is said of the
 * chapters before it in its own edition only, as the numbers of two editions do not tell which comes first.
 */
@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class MergedWorkSpoilerGateTest {

    @Autowired
    private JdbcClient jdbc;

    private long author;
    private long viewer;
    private List<Long> own;
    private List<Long> merged;

    @BeforeEach
    void mergedWork() {
        author = member("author");
        viewer = member("viewer");
        long work = jdbc.sql("""
                INSERT INTO novels (title, author, created_at, updated_at)
                VALUES ('Work', 'Author', now(), now()) RETURNING id
                """).query(Long.class).single();
        own = chapters(work, "own");
        merged = chapters(work, "merged");
    }

    @Test
    void aChapterReadInOneEditionOpensTheEarlierChaptersOfThatEditionAlone() {
        read(merged.get(2));

        assertThat(open(merged.get(1))).isTrue();
        assertThat(open(own.get(1))).isFalse();

        read(own.get(1));

        assertThat(open(own.getFirst())).isTrue();
        assertThat(open(own.get(2))).isFalse();
    }

    @Test
    void aWorkStartedInEitherEditionHidesWhatIsSaidOfTheChaptersNotReachedInTheOther() {
        assertThat(open(own.get(2))).isTrue();

        read(merged.getFirst());

        assertThat(open(own.get(2))).isFalse();
        assertThat(jdbc.sql("SELECT spoiler_open(?, ?, ?)").params(author, author, own.get(2))
                .query(Boolean.class).single()).isTrue();
    }

    @Test
    void aReadChapterOpensOnlyItsCurrentCataloguePosition() {
        read(own.getLast());
        assertThat(open(own.get(1))).isTrue();

        jdbc.sql("UPDATE member_chapter SET chapter_id = NULL WHERE user_id = ?").param(viewer).update();
        assertThat(open(own.get(1))).isFalse();

        jdbc.sql("UPDATE member_chapter SET chapter_id = ? WHERE user_id = ?").params(own.getFirst(), viewer).update();
        assertThat(open(own.getFirst())).isTrue();
        assertThat(open(own.get(1))).isFalse();
    }

    private boolean open(long chapter) {
        return jdbc.sql("SELECT spoiler_open(?, ?, ?)").params(viewer, author, chapter)
                .query(Boolean.class).single();
    }

    private void read(long chapter) {
        new MemberRows(jdbc).read(viewer, chapter);
    }

    private long member(String pseudo) {
        return jdbc.sql("""
                INSERT INTO users (pseudo, email, created_at, updated_at)
                VALUES (?, ? || '@spoiler.test', now(), now()) RETURNING id
                """).params(pseudo, pseudo).query(Long.class).single();
    }

    /** An edition of the work with its chapters 1 to 3, by number. */
    private List<Long> chapters(long work, String address) {
        return jdbc.sql("""
                WITH edition AS (
                    INSERT INTO novel_editions (novel_id, source, address, language)
                    VALUES (?, 'legacy', ?, 'en') RETURNING id, novel_id)
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, number, 'Chapter', now(), '/c/' || number
                FROM edition, generate_series(1, 3) AS number ORDER BY number RETURNING id
                """).params(work, address + work).query((row, number) -> row.getLong("id")).list();
    }
}

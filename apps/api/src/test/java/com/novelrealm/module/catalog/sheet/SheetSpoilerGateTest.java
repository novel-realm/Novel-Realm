package com.novelrealm.module.catalog.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Types;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

/**
 * The spoiler gate of the database on an edition the reports filled: the server numbers its chapters in the order the
 * site lists them, and a chapter a report added before chapters the edition held, or one whose number at the site is
 * lower, never opens what is said of the chapters it precedes.
 */
@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class SheetSpoilerGateTest {

    @Autowired
    private JdbcClient jdbc;

    private long author;
    private long viewer;
    private long edition;
    private long novel;

    @BeforeEach
    void reportedEdition() {
        author = member("author");
        viewer = member("viewer");
        novel = jdbc.sql("""
                INSERT INTO novels (title, author, created_at, updated_at)
                VALUES ('Saga', 'Author', now(), now()) RETURNING id
                """).query(Long.class).single();
        edition = jdbc.sql("""
                INSERT INTO novel_editions (novel_id, source, address, language)
                VALUES (?, 'romans', '/roman/saga', 'fr') RETURNING id
                """).params(novel).query(Long.class).single();
    }

    @Test
    void aPrologueTheSiteListsFirstOpensNothingOfTheChaptersAfterIt() {
        long prologue = chapter(1, null, false);
        long one = chapter(2, BigDecimal.ONE, false);

        read(prologue);

        assertThat(open(one)).isFalse();
        assertThat(open(prologue)).isTrue();
    }

    @Test
    void aChapterListedLateOpensItselfAloneAndAChapterReadLaterOpensTheEarlierOnes() {
        long two = chapter(1, new BigDecimal("2"), false);
        long three = chapter(2, new BigDecimal("3"), false);
        long reuploaded = chapter(3, new BigDecimal("2.5"), true);
        long unnumbered = chapter(4, null, false);

        read(reuploaded);

        assertThat(open(reuploaded)).isTrue();
        assertThat(open(three)).isFalse();
        assertThat(open(two)).isFalse();

        read(unnumbered);

        assertThat(open(three)).isTrue();
        assertThat(open(two)).isTrue();
    }

    @Test
    void aChapterWhoseNumberAtTheSiteIsLowerOpensNothingOfTheChaptersNumberedAfterIt() {
        long three = chapter(1, new BigDecimal("3"), false);
        long earlier = chapter(2, new BigDecimal("1.5"), false);

        read(earlier);

        assertThat(open(three)).isFalse();
        assertThat(open(earlier)).isTrue();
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
                VALUES (?, ? || '@sheet-spoiler.test', now(), now()) RETURNING id
                """).params(pseudo, pseudo).query(Long.class).single();
    }

    /** A chapter of the edition at this ordinal, with its number at the site, which a report listed late or not. */
    private long chapter(int ordinal, @Nullable BigDecimal sourceNumber, boolean listedLate) {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, source_number, listed_late, title,
                                      address, created_at)
                VALUES (:novel, :edition, :ordinal, :number, :late, 'Chapter', '/roman/saga/' || :ordinal, now())
                RETURNING id
                """)
                .param("novel", novel)
                .param("edition", edition)
                .param("ordinal", ordinal)
                .param("number", sourceNumber, Types.NUMERIC)
                .param("late", listedLate)
                .query(Long.class).single();
    }
}

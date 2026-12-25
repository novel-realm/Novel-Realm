package com.novelrealm.module.catalog.curation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.curation.DuplicatedNovelListResponse.DuplicatedNovelResponse;
import com.novelrealm.module.catalog.curation.DuplicatedNovelListResponse.DuplicatedWorkResponse;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class DuplicatedNovelServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private DuplicatedNovelService duplicates;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void theNovelWithTheMostReadersOverItsWorksComesFirst() {
        rows.novel("Harbour", "chikari", 3);
        long harbour = rows.novel("HARBOUR", "novelbin", 3);
        long lantern = rows.novel("Lantern City", "chikari", 3);
        long lanternTwin = rows.novel("Lantern-City", "novelbin", 3);
        rows.reads(rows.opens(rows.member("One", 40), harbour), 1, 1000);
        rows.reads(rows.opens(rows.member("Two", 40), lantern), 1, 1000);
        rows.leaves(rows.opens(rows.member("Three", 40), lanternTwin), 1, 30);

        assertThat(duplicates.duplicates().novels()).extracting(DuplicatedNovelResponse::title)
                .containsSubsequence("Lantern City", "HARBOUR");
    }

    @Test
    void theMostDiscussedWorkComesFirstAndNamesTheNovel() {
        long quiet = rows.novel("lantern city", "chikari", 3);
        long discussed = rows.novel("Lantern City", "novelbin", 3);
        long talker = rows.member("Talker", 40);
        rows.reads(rows.opens(talker, quiet), 1, 1000);
        rows.comments(talker, rows.chapter(discussed, 1), "Hello", 60);
        rows.annotates(talker, rows.chapter(discussed, 1), "COMMENT", 60);
        rows.reviews(talker, discussed, 5, "Great", 60);

        DuplicatedNovelResponse novel = only("Lantern City");

        assertThat(novel.works()).extracting(DuplicatedWorkResponse::novelId, DuplicatedWorkResponse::readers,
                DuplicatedWorkResponse::comments, DuplicatedWorkResponse::reviews)
                .containsExactly(tuple(discussed, 0L, 2L, 1L), tuple(quiet, 1L, 0L, 0L));
        assertThat(novel.works().getFirst().sources()).containsExactly("novelbin");
    }

    @Test
    void theAuthorsAreComparedAsTheTitlesAreAndABlankOneMatchesAny() {
        written(rows.novel("Lantern City", "chikari", 1), "J. R. Penn");
        written(rows.novel("Lantern City", "novelbin", 1), "j.r. penn");
        long blank = rows.novel("Lantern City", "royalroad", 1);
        written(blank, "");

        assertThat(only("Lantern City").sameAuthor()).isTrue();

        written(blank, "Somebody Else");

        assertThat(only("Lantern City").sameAuthor()).isFalse();
    }

    @Test
    void aNovelOfOneWorkIsNoDuplicate() {
        rows.publishes(rows.novel("Lantern City", "chikari", 1), "novelbin", "en", 1);

        assertThat(duplicates.duplicates().novels()).extracting(DuplicatedNovelResponse::title)
                .doesNotContain("Lantern City");
    }

    private void written(long novel, String author) {
        jdbc.sql("UPDATE novels SET author = ? WHERE id = ?").params(author, novel).update();
    }

    private DuplicatedNovelResponse only(String title) {
        return duplicates.duplicates().novels().stream().filter(novel -> novel.title().equals(title))
                .reduce((one, other) -> {
                    throw new AssertionError("Two groups named " + title);
                }).orElseThrow();
    }
}
